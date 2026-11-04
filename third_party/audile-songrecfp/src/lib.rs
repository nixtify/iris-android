// Iris: host tests cover fingerprint generation; JNI only builds on Android.

mod fingerprinting {
    pub mod algorithm;
    mod hanning;
    pub mod signature_format;
}

#[cfg(target_os = "android")]
mod android_bridge {
use super::fingerprinting;
use core::ffi::c_void;
use fingerprinting::algorithm::SignatureGenerator;
use jni::errors::Error;
use jni::objects::{JClass, JShortArray, JString};
use jni::sys::{jint, JNI_VERSION_1_6};
use jni::vm::JavaVM;
use jni::{Env, NativeMethod};

const SONGREC_SIGNATURE_METHODS: &[NativeMethod] = &[
    jni::native_method! {
        static fn fromPcm16Mono16kHz(samples: [jshort]) -> JString,
        fn = from_pcm16_mono_16khz_impl,
    },
];

fn from_pcm16_mono_16khz_impl<'local>(
    env: &mut Env<'local>,
    _class: JClass<'local>,
    samples: JShortArray<'local>,
) -> Result<JString<'local>, Error> {
    let size = samples.len(env)?;
    let mut buffer = vec![0i16; size];
    samples.get_region(env, 0, &mut buffer)?;

    let uri = SignatureGenerator::make_signature_from_buffer(&buffer)
        .encode_to_uri()
        .map_err(|e| Error::ParseFailed(format!("songrecfp: Failed to encode signature: {e}")))?;

    JString::from_str(env, uri)
}

fn register_songrec_signature_natives(env: &mut Env<'_>) -> Result<(), Error> {
    let class = env.find_class(jni::jni_str!(
        "org/stypox/dicio/iris/music/SongRecSignature"
    ))?;
    unsafe { env.register_native_methods(class, SONGREC_SIGNATURE_METHODS) }
}

#[unsafe(no_mangle)]
pub extern "system" fn JNI_OnLoad(vm: *mut jni::sys::JavaVM, _: *mut c_void) -> jint {
    let vm = unsafe { JavaVM::from_raw(vm) };

    let result = vm.attach_current_thread(|env| -> Result<(), Error> {
        register_songrec_signature_natives(env)?;
        Ok(())
    });

    if result.is_err() {
        return 0;
    }

    JNI_VERSION_1_6
}

}

#[cfg(test)]
mod tests {
    use super::fingerprinting::algorithm::SignatureGenerator;
    #[test]
    fn pcm_to_signature_is_deterministic() {
        let samples: Vec<i16> = (0..192_000).map(|i| {
            let frequency = 330.0 + ((i / 8_000) % 11) as f64 * 73.0;
            ((i as f64 * frequency * 2.0 * std::f64::consts::PI / 16_000.0).sin() * 12_000.0) as i16
        }).collect();
        let a = SignatureGenerator::make_signature_from_buffer(&samples).encode_to_uri().unwrap();
        let b = SignatureGenerator::make_signature_from_buffer(&samples).encode_to_uri().unwrap();
        println!("IRIS_SYNTHETIC_SIGNATURE={}", a);
        assert_eq!(a,b);
        assert!(a.starts_with("data:audio/vnd.shazam.sig;base64,"));
        assert!(a.len() > 100);
    }
}
