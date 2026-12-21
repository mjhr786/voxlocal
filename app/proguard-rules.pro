# Minify stays off until the release pull request. The keep rule is already here
# so the JNI class name cannot be renamed once minify is turned on.
-keep class app.voxlocal.engine.NativeBridge {
    native <methods>;
}
