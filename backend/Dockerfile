# 배포용 백엔드 이미지. 켜는 방법은 infra/README.md에 있다
FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /app
COPY gradlew settings.gradle build.gradle ./
COPY gradle ./gradle
# 코드만 바뀌면 라이브러리를 다시 받지 않는다
RUN ./gradlew dependencies --no-daemon > /dev/null
COPY src/main ./src/main
# 시험은 CI의 backend test에서 돌린다
RUN ./gradlew bootJar --no-daemon

FROM eclipse-temurin:21-jre-alpine
RUN adduser -S -H rethere
USER rethere
COPY --from=build /app/build/libs/*.jar /app.jar
ENTRYPOINT ["java", "-jar", "/app.jar"]
