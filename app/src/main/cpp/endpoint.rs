// One Silero state per recording. Android supplies mono 16 kHz PCM.
use tinyasr::{Vad, VadState};

struct Detector {
    model: Vad,
    state: VadState,
    voiced: usize,
    quiet: usize,
}

#[unsafe(no_mangle)]
pub unsafe extern "C" fn vox_detector(bytes: *const u8, len: usize) -> *mut std::ffi::c_void {
    let Ok(model) = Vad::from_onnx(unsafe { std::slice::from_raw_parts(bytes, len) }) else {
        return std::ptr::null_mut();
    };
    Box::into_raw(Box::new(Detector {
        model, state: VadState::new(), voiced: 0, quiet: 0,
    })).cast()
}

#[unsafe(no_mangle)]
pub unsafe extern "C" fn vox_pause(ptr: *mut std::ffi::c_void, pcm: *const f32, frames: i32) -> bool {
    let d = unsafe { &mut *ptr.cast::<Detector>() };
    let p = d.model.chunk(&mut d.state, unsafe { std::slice::from_raw_parts(pcm, 512) });
    // Require 96 ms of speech. Hysteresis keeps softer trailing sounds.
    if p >= 0.5 || (d.voiced >= 3 && p >= 0.3) {
        d.voiced += 1;
        d.quiet = 0;
    } else if d.voiced < 3 {
        d.voiced = 0;
    } else {
        d.quiet += 1;
    }
    if d.quiet >= frames.clamp(15, 157) as usize {
        d.voiced = 0;
        d.quiet = 0;
        return true;
    }
    false
}

#[unsafe(no_mangle)]
pub unsafe extern "C" fn vox_free_detector(ptr: *mut std::ffi::c_void) {
    if !ptr.is_null() {
        drop(unsafe { Box::from_raw(ptr.cast::<Detector>()) });
    }
}
