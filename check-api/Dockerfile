# Container for the website's message checker (Render free web service; also runs as a Hugging Face Docker Space).
# Builds the app's own detection engine (:core) from the public repository at the exact commit
# of app v1.40.0, so the website and the phone give the same verdict, and joins the same AI model.
# Build context: this folder (check-api/), which is also the Space repository's root.

# ---------- source: the engine at app v1.40.0 ----------
# alpine/git already has git, so the build needs no package mirror.
FROM alpine/git:2.47.2 AS src
ARG REPO=https://github.com/nexzerf/scamsense.git
# App v1.40.0
ARG COMMIT=18b31f07a16ee52ff7f56cc83fb03d9d20d35a04
WORKDIR /src
RUN git init -q repo && cd repo \
 && git remote add origin "$REPO" \
 && git sparse-checkout set --cone core gradle models/message-ai-v3-mix \
 && git fetch -q --depth 1 --filter=blob:none origin "$COMMIT" \
 && git checkout -q FETCH_HEAD \
 && test "$(git rev-parse HEAD)" = "$COMMIT" \
 && rm -rf .git

# ---------- build ----------
FROM eclipse-temurin:17-jdk AS build
ARG MODEL_SHA256=dbd5a3718e6f849b25ba2aafb66b0344bce9d940eb9f817052aa116482602a9f
ARG VOCAB_SHA256=7f7b7e0709e5c928d22ddbde9d6e838220dff7f7f18d7582de572fe0fcda3384
COPY --from=src /src/repo /src/repo
WORKDIR /src/repo
COPY build.gradle.kts check-api/build.gradle.kts
COPY src check-api/src
# Only the engine and this server: the Android app is not needed here.
RUN printf '%s\n' \
      'pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }' \
      'dependencyResolutionManagement { repositories { google(); mavenCentral() } }' \
      'rootProject.name = "ScamSense"' \
      'include(":core", ":check-api")' > settings.gradle.kts \
 && chmod +x gradlew \
 && ./gradlew -q --no-daemon :check-api:fatJar
RUN mkdir -p /out/model \
 && cat models/message-ai-v3-mix/model.int8.onnx.part* > /out/model/model.int8.onnx \
 && cp models/message-ai-v3-mix/vocab.tsv /out/model/vocab.tsv \
 && echo "$MODEL_SHA256  /out/model/model.int8.onnx" | sha256sum -c - \
 && echo "$VOCAB_SHA256  /out/model/vocab.tsv" | sha256sum -c - \
 && cp check-api/build/libs/check-api.jar /out/check-api.jar

# ---------- run ----------
FROM eclipse-temurin:17-jre
# Run as a non-root user, uid 1000 (the image's own "ubuntu" user; Hugging Face Spaces expect 1000).
COPY --from=build --chown=1000:1000 /out /app
USER 1000:1000
ENV PORT=7860 MODEL_DIR=/app/model ALLOWED_ORIGINS=https://ontummai.pncs.space,https://ontummai.vercel.app
EXPOSE 7860
# Sized for 512 MB: most memory is ONNX Runtime's (native), so the Java heap stays small.
# Measured with these flags: about 435 MB resident after checks.
CMD ["java", "-Xmx160m", "-XX:+UseSerialGC", "-XX:MaxMetaspaceSize=64m", "-Xss512k", "-XX:TieredStopAtLevel=1", "-jar", "/app/check-api.jar"]
