# 배포용 앱 이미지입니다. 빌드 컨텍스트는 backend/입니다. 로컬 개발은 저장소 루트의 compose.yaml(MySQL만)과 backend/에서 ./gradlew bootRun을 씁니다.
# 비밀값은 이미지에 넣지 않고 실행할 때 환경 변수로 받습니다(.env.example). 프로필을 지정하지 않으므로 /dev/login은 열리지 않습니다.

# 빌드: 테스트는 CI에서 돌리므로 jar만 만든다
FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace
COPY gradlew settings.gradle.kts build.gradle.kts ./
COPY gradle gradle
RUN ./gradlew --no-daemon dependencies > /dev/null
COPY src/main src/main
RUN ./gradlew --no-daemon bootJar

# 실행: JRE만 두고 root가 아닌 사용자로 실행한다
FROM eclipse-temurin:21-jre
ENV TZ=Asia/Seoul
RUN useradd --system --uid 10001 --no-create-home app
WORKDIR /app
COPY --from=build /workspace/build/libs/*.jar app.jar
USER app
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
