FROM eclipse-temurin:17-jdk-jammy

RUN apt-get update \
    && apt-get install -y --no-install-recommends bash ca-certificates curl git unzip \
    && rm -rf /var/lib/apt/lists/*

ENV ANDROID_HOME=/opt/android-sdk \
    ANDROID_SDK_ROOT=/opt/android-sdk
ENV PATH="${PATH}:${ANDROID_HOME}/cmdline-tools/latest/bin:${ANDROID_HOME}/platform-tools"

COPY install-android-sdk.sh /tmp/install-android-sdk.sh
RUN chmod +x /tmp/install-android-sdk.sh \
    && /tmp/install-android-sdk.sh \
    && chmod -R a+rX /opt/android-sdk
