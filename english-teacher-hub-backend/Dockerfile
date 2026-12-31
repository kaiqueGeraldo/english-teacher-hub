FROM eclipse-temurin:21-jdk AS build
WORKDIR /build
COPY pom.xml mvnw ./
COPY .mvn/ .mvn/
RUN chmod +x mvnw && ./mvnw -B dependency:go-offline
COPY src/ src/
RUN ./mvnw -B -DskipTests package

FROM eclipse-temurin:21-jre AS runtime
WORKDIR /app
COPY --from=build /build/target/*.jar /app/api.jar
RUN mkdir -p /app/.data/storage && chown -R 10001:10001 /app/.data
USER 10001:10001
ARG PORT=8080
EXPOSE ${PORT:-8080}
HEALTHCHECK --interval=5s --timeout=4s --start-period=40s --retries=12 \
    CMD ["bash", "-ec", "exec 3<>/dev/tcp/127.0.0.1/${PORT:-8080}; printf 'GET /health HTTP/1.0\\r\\nHost: localhost\\r\\n\\r\\n' >&3; read -r protocol status rest <&3; test \"$status\" = 200"]
ENTRYPOINT ["sh", "-c", "exec java $JAVA_TOOL_OPTIONS -jar /app/api.jar"]
