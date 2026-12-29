FROM maven:3.9.9-eclipse-temurin-21 AS builder
WORKDIR /app
COPY pom.xml .
COPY dawn-common/pom.xml dawn-common/
COPY dawn-identity/pom.xml dawn-identity/
COPY dawn-catalog/pom.xml dawn-catalog/
COPY dawn-cinema/pom.xml dawn-cinema/
COPY dawn-reporting/pom.xml dawn-reporting/
COPY dawn-booking/pom.xml dawn-booking/
COPY dawn-notification/pom.xml dawn-notification/
COPY dawn-payment/pom.xml dawn-payment/
COPY dawn-ai/pom.xml dawn-ai/
COPY dawn-web/pom.xml dawn-web/
COPY . .
RUN --mount=type=cache,target=/root/.m2 mvn install -DskipTests -pl dawn-web -am

FROM eclipse-temurin:21-jre-alpine AS runtime
RUN addgroup -S cineplex && adduser -S cineplex -G cineplex \
    && apk add --no-cache curl tzdata
WORKDIR /app

COPY --from=builder --chown=cineplex:cineplex /app/dawn-web/target/dawn-web-0.0.1-SNAPSHOT.jar /app/app.jar

USER cineplex
EXPOSE 8888

ENV JAVA_OPTS="-XX:+UseZGC -XX:+ZGenerational -XX:MaxRAMPercentage=75.0 -XX:+ExitOnOutOfMemoryError -Djava.security.egd=file:/dev/./urandom"
HEALTHCHECK --interval=30s --timeout=5s --start-period=45s --retries=3 \
    CMD curl -fsS http://127.0.0.1:8888/actuator/health || exit 1

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
