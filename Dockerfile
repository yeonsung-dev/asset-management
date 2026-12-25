# 1단계: JDK로 jar를 만든다
FROM eclipse-temurin:25-jdk AS build
WORKDIR /src
# 의존성을 먼저 받아 두면 소스만 바뀌었을 때 다시 받지 않는다
COPY gradlew build.gradle settings.gradle ./
COPY gradle gradle
RUN ./gradlew dependencies --configuration runtimeClasspath --no-daemon -q > /dev/null
COPY src src
RUN ./gradlew bootJar --no-daemon -q

# 2단계: 실행에 필요한 JRE와 jar만 담는다. 소스와 빌드 도구는 들어가지 않는다
FROM eclipse-temurin:25-jre
WORKDIR /app
COPY --from=build /src/build/libs/*.jar app.jar
# 앱이 뚫려도 컨테이너 안의 관리자(root) 권한은 없게 한다
RUN useradd --system --no-create-home app
USER app
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
