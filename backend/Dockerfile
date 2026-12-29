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
RUN --mount=type=cache,target=/root/.m2 mvn install -DskipTests -pl dawn-web -am \
    && java -Djarmode=tools -jar /app/dawn-web/target/dawn-web-0.0.1-SNAPSHOT.jar extract --destination /app/extracted \
    && mv /app/extracted/dawn-web-0.0.1-SNAPSHOT.jar /app/extracted/app.jar

FROM eclipse-temurin:21-jre-alpine AS runtime
RUN addgroup -S cineplex && adduser -S cineplex -G cineplex \
    && apk add --no-cache curl tzdata
WORKDIR /app

COPY --from=builder --chown=cineplex:cineplex /app/extracted/lib/ /app/extracted/lib/
COPY --from=builder --chown=cineplex:cineplex /app/extracted/app.jar /app/extracted/app.jar

USER cineplex
# Java 21 AppCDS training pass (equivalent to Java 25 -XX:AOTCache, cuts cold startup time)
RUN java -XX:ArchiveClassesAtExit=/app/app.jsa \
        -Dspring.context.exit=onRefresh \
        -Dspring.flyway.enabled=false \
        -Dspring.autoconfigure.exclude=org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration,org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration,org.springframework.boot.autoconfigure.amqp.RabbitAutoConfiguration \
        -jar /app/extracted/app.jar || true

EXPOSE 8888

ENV JAVA_OPTS="-XX:+UseZGC -XX:+ZGenerational -XX:MaxRAMPercentage=75.0 -XX:+ExitOnOutOfMemoryError -XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath=/tmp -Djava.security.egd=file:/dev/./urandom"
HEALTHCHECK --interval=30s --timeout=5s --start-period=45s --retries=3 \
    CMD curl -fsS http://127.0.0.1:8888/actuator/health || exit 1

ENTRYPOINT ["sh", "-c", "CDS_FLAG=''; if [ -f /app/app.jsa ]; then CDS_FLAG='-XX:SharedArchiveFile=/app/app.jsa'; fi; exec java $CDS_FLAG $JAVA_OPTS -jar /app/extracted/app.jar"]
