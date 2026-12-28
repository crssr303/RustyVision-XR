use jni::JNIEnv;
use jni::objects::JClass;
use jni::sys::{jboolean, jfloat, jint};
use once_cell::sync::Lazy;
use std::sync::Mutex;
use std::f32::consts::PI;

#[derive(Clone, Copy, PartialEq)]
pub enum AppOrientation {
    Portrait = 0,
    Landscape = 1,
    Ultrawide = 2,
}

#[derive(Clone, Copy)]
pub struct VrSettings {
    pub camera_enabled: bool,      // Manual ON/OFF toggle for 360 Panorama battery saving
    pub wide_lens: bool,           // 1x Main vs 0.5x Ultra-Wide
    pub ipd_mm: f32,               // Distance between lenses (default 62.0mm)
    pub screen_to_lens_mm: f32,    // Default 42.0mm
    pub distortion_k1: f32,        // Straighten edges (0.0 to 1.5)
    pub text_sharpness: f32,       // RCAS sharpening (0.0 to 1.0)
    pub room_scale: f32,           // Virtual room scale
    pub pinch_sensitivity: f32,    // Pinch click threshold
    pub min_hand_scale: f32,       // Proximity filter: ignores people standing far away
    pub gaze_click_enabled: bool,  // Click by looking (no hands)
    pub dual_hand_mode: bool,      // Track both hands
    pub orientation: AppOrientation,
}

impl Default for VrSettings {
    fn default() -> Self {
        Self {
            camera_enabled: true,
            wide_lens: true,
            ipd_mm: 62.0,
            screen_to_lens_mm: 42.0,
            distortion_k1: 0.22,
            text_sharpness: 0.80,
            room_scale: 1.0,
            pinch_sensitivity: 1.0,
            min_hand_scale: 0.14, // Hands smaller than 14% of frame are ignored (background people)
            gaze_click_enabled: false,
            dual_hand_mode: false,
            orientation: AppOrientation::Landscape,
        }
    }
}

// One Euro Filter for jitter-free Apple Vision Pro-like hand cursor
pub struct OneEuroFilter {
    min_cutoff: f32,
    beta: f32,
    d_cutoff: f32,
    x_prev: Option<f32>,
    dx_prev: f32,
}

impl OneEuroFilter {
    pub fn new(min_cutoff: f32, beta: f32) -> Self {
        Self {
            min_cutoff,
            beta,
            d_cutoff: 1.0,
            x_prev: None,
            dx_prev: 0.0,
        }
    }

    fn alpha(cutoff: f32, dt: f32) -> f32 {
        let tau = 1.0 / (2.0 * PI * cutoff);
        1.0 / (1.0 + tau / dt.max(0.001))
    }

    pub fn filter(&mut self, x: f32, dt: f32) -> f32 {
        let x_prev = match self.x_prev {
            Some(v) => v,
            None => {
                self.x_prev = Some(x);
                return x;
            }
        };

        let dx = (x - x_prev) / dt.max(0.001);
        let a_d = Self::alpha(self.d_cutoff, dt);
        let dx_hat = a_d * dx + (1.0 - a_d) * self.dx_prev;

        let cutoff = self.min_cutoff + self.beta * dx_hat.abs();
        let a = Self::alpha(cutoff, dt);
        let x_hat = a * x + (1.0 - a) * x_prev;

        self.x_prev = Some(x_hat);
        self.dx_prev = dx_hat;
        x_hat
    }
}

pub struct EngineState {
    pub settings: VrSettings,
    pub filter_x: OneEuroFilter,
    pub filter_y: OneEuroFilter,
    pub cursor_x: f32,
    pub cursor_y: f32,
    pub is_pinching: bool,
    pub hand_valid: bool,
}

static ENGINE: Lazy<Mutex<EngineState>> = Lazy::new(|| {
    Mutex::new(EngineState {
        settings: VrSettings::default(),
        filter_x: OneEuroFilter::new(1.2, 0.05),
        filter_y: OneEuroFilter::new(1.2, 0.05),
        cursor_x: 0.5,
        cursor_y: 0.5,
        is_pinching: false,
        hand_valid: false,
    })
});

#[no_mangle]
pub extern "system" fn Java_com_rustyvision_xr_RustBridge_initEngine(_env: JNIEnv, _class: JClass) {
    android_logger::init_once(
        android_logger::Config::default().with_max_level(log::LevelFilter::Info),
    );
    log::info!("RustyVision XR Core Engine Initialized!");
}

#[no_mangle]
pub extern "system" fn Java_com_rustyvision_xr_RustBridge_updateHandTracking(
    _env: JNIEnv,
    _class: JClass,
    raw_x: jfloat,
    raw_y: jfloat,
    hand_size: jfloat,
    pinch_dist: jfloat,
    dt: jfloat,
) -> jboolean {
    let mut state = ENGINE.lock().unwrap();

    // 1. Proximity Check: Ignore distant hands (e.g., someone standing across the room)
    if hand_size < state.settings.min_hand_scale {
        state.hand_valid = false;
        state.is_pinching = false;
        return 0;
    }

    // 2. Smooth coordinates with One Euro Filter
    state.cursor_x = state.filter_x.filter(raw_x, dt);
    state.cursor_y = state.filter_y.filter(raw_y, dt);
    state.hand_valid = true;

    // 3. Pinch with Hysteresis (prevents accidental double-clicks)
    let enter_thresh = 0.045 * state.settings.pinch_sensitivity;
    let exit_thresh = 0.065 * state.settings.pinch_sensitivity;

    if !state.is_pinching && pinch_dist < enter_thresh {
        state.is_pinching = true;
    } else if state.is_pinching && pinch_dist > exit_thresh {
        state.is_pinching = false;
    }

    if state.is_pinching { 1 } else { 0 }
}

#[no_mangle]
pub extern "system" fn Java_com_rustyvision_xr_RustBridge_setCameraEnabled(
    _env: JNIEnv,
    _class: JClass,
    enabled: jboolean,
) {
    let mut state = ENGINE.lock().unwrap();
    state.settings.camera_enabled = enabled != 0;
}

#[no_mangle]
pub extern "system" fn Java_com_rustyvision_xr_RustBridge_setWideLens(
    _env: JNIEnv,
    _class: JClass,
    wide: jboolean,
) {
    let mut state = ENGINE.lock().unwrap();
    state.settings.wide_lens = wide != 0;
}

#[no_mangle]
pub extern "system" fn Java_com_rustyvision_xr_RustBridge_setOrientation(
    _env: JNIEnv,
    _class: JClass,
    mode: jint,
) {
    let mut state = ENGINE.lock().unwrap();
    state.settings.orientation = match mode {
        0 => AppOrientation::Portrait,
        2 => AppOrientation::Ultrawide,
        _ => AppOrientation::Landscape,
    };
}
