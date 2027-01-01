use std::env;
use std::path::PathBuf;

fn main() {
    println!("cargo:rerun-if-env-changed=GECKO_SDK_DIR");
    println!("cargo:rerun-if-changed=src/platform/gecko/shim/gecko_shim.cpp");
    println!("cargo:rerun-if-changed=src/platform/gecko/shim/gecko_shim.h");

    // Upstream Gunwale asset bundling (ui/chrome, ui/overlay, ui/pages, locales)
    // continues unchanged into OUT_DIR/min/.
    let sdk = env::var("GECKO_SDK_DIR").map(PathBuf::from).ok();

    if let Some(sdk_dir) = sdk {
        let include = sdk_dir.join("include");
        let lib = sdk_dir.join("lib");

        let mut build = cc::Build::new();
        build
            .cpp(true)
            .std("c++17")
            .file("src/platform/gecko/shim/gecko_shim.cpp")
            .include(&include)
            .include(include.join("mozilla"))
            .define("MOZILLA_INTERNAL_API", None)
            .define("XP_UNIX", if cfg!(unix) { Some("1") } else { None })
            .define("XP_WIN", if cfg!(windows) { Some("1") } else { None });

        build.compile("openbro_gecko_shim");
        println!("cargo:rustc-link-search=native={}", lib.display());
        println!("cargo:rustc-link-lib=dylib=xul");
        println!("cargo:rustc-link-lib=dylib=mozglue");
        println!("cargo:rustc-cfg=have_gecko_sdk");
    } else {
        println!(
            "cargo:warning=GECKO_SDK_DIR is not set; building stubbed Gecko runtime bridge for type-checking."
        );
    }
}
