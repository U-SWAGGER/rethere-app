# 배포용 백엔드 이미지. 켜는 방법은 infra/README.md에 있다
FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /app
COPY gradlew settings.gradle build.gradle ./
COPY gradle ./gradle
# 코드만 바뀌면 라이브러리를 다시 받지 않는다. gradlew dependencies는 목록만 받고 파일은 거의 받지 않아서,
# 빈 프로그램을 한 번 만들어 아래의 bootJar가 쓸 것을 모두 받아 둔다
RUN mkdir -p src/main/java && echo 'class Empty { public static void main(String[] args) {} }' > src/main/java/Empty.java \
  && ./gradlew bootJar --no-daemon && rm -r src build
COPY src/main ./src/main
# 시험은 CI의 backend test에서 돌린다
RUN ./gradlew bootJar --no-daemon

FROM eclipse-temurin:21-jre-alpine
# 사진과 로그의 볼륨은 이 폴더의 주인을 물려받는다. 로그는 모니터링이 다른 사용자로 읽는다. 번호가 바뀌면 전에 만든 볼륨에 쓸 수 없어서 고정한다
RUN adduser -S -H -u 10001 rethere && install -d -o rethere -m 700 /photos && install -d -o rethere -m 755 /logs
USER rethere
COPY --from=build /app/build/libs/*.jar /app.jar
ENTRYPOINT ["java", "-jar", "/app.jar"]
