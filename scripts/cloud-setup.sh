#!/bin/bash
# Prepares a Claude cloud session (Ubuntu, root) to build this app: Java 25, the Android SDK and a
# mirror of Maven Central. The environment's network access must allow dl.google.com. This project also
# asks Gradle for JetBrains' Java: see "Claude cloud sessions" in AGENTS.md.
# Run it in a session, or paste it into the environment's "Setup script" box.
# It accepts Google's Android SDK licences for you. Safe to run twice.
set -Eeuo pipefail
# A failing setup script would stop the session from starting, so report a failure and carry on.
trap 'echo "Cloud setup did not finish: run scripts/cloud-setup.sh in the session to see why." >&2; exit 0' ERR
: "${HOME:=/root}"

sdk=/opt/android-sdk
jdk=/usr/lib/jvm/java-25-openjdk-amd64

if [ ! -x "$jdk/bin/javac" ]; then
  apt-get update -qq || true
  apt-get install -y -qq openjdk-25-jdk-headless
fi

if [ ! -x "$sdk/cmdline-tools/latest/bin/sdkmanager" ]; then
  tmp=$(mktemp -d)
  curl -sSfL -o "$tmp/tools.zip" https://dl.google.com/android/repository/commandlinetools-linux-17093898_latest.zip
  unzip -q "$tmp/tools.zip" -d "$tmp"
  mkdir -p "$sdk/cmdline-tools"
  mv "$tmp/cmdline-tools" "$sdk/cmdline-tools/latest"
  rm -rf "$tmp"
fi
# Installing a package accepts its licence, so the build can download newer versions by itself.
# "yes" ends with a broken pipe, which is not a failure: the check below looks at what got installed.
yes | JAVA_HOME="$jdk" "$sdk/cmdline-tools/latest/bin/sdkmanager" \
  "platform-tools" "platforms;android-37.0" "build-tools;37.0.0" > /dev/null || true
if [ ! -d "$sdk/platforms/android-37.0" ] || [ ! -d "$sdk/build-tools/37.0.0" ]; then
  echo "The Android SDK packages were not installed. Is dl.google.com allowed?" >&2
  false
fi

# Gradle itself must run on Java 25: on the image's Java 21 the build fails with "invalid source release: 25".
mkdir -p "$HOME/.gradle"
if ! grep -qs '^org.gradle.java.home=' "$HOME/.gradle/gradle.properties"; then
  echo "org.gradle.java.home=$jdk" >> "$HOME/.gradle/gradle.properties"
fi

# Gradle settings for every project in this session.
mkdir -p "$HOME/.gradle/init.d"
cat > "$HOME/.gradle/init.d/cloud-session.gradle" <<'GRADLE'
// A fresh checkout has no local.properties: tell the Android build where the SDK is.
beforeSettings { settings ->
    def local = new File(settings.rootDir, 'local.properties')
    if (!local.exists()) local.text = 'sdk.dir=/opt/android-sdk\n'
}
// Maven Central often refuses cloud sessions (HTTP 429 "Too Many Requests"): use Google's mirror of it.
def mirror = 'https://maven-central.storage-download.googleapis.com/maven2/'
def useMirror = { repositories ->
    repositories.configureEach { repository ->
        if (repository instanceof MavenArtifactRepository && repository.url.host == 'repo.maven.apache.org') {
            repository.url = mirror
        }
    }
}
beforeSettings { settings -> useMirror(settings.pluginManagement.repositories) }
settingsEvaluated { settings ->
    useMirror(settings.pluginManagement.repositories)
    useMirror(settings.dependencyResolutionManagement.repositories)
}
// Screenshot tests download the Android framework from Maven Central while they run.
allprojects {
    tasks.withType(Test).configureEach { systemProperty 'robolectric.dependency.repo.url', mirror }
}
GRADLE

echo "Cloud setup done. Build with: ./gradlew test assembleDebug"
