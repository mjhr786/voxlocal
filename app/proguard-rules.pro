# Release minify is on. Debug stays unminified. Keep the JNI class names.
-keep class app.voxlocal.engine.NativeBridge {
    native <methods>;
}
-keep class app.voxlocal.engine.PolishNativeBridge {
    native <methods>;
}
