FROM eclipse-temurin:21-jdk
WORKDIR /app
COPY target/*.jar /app/api.jar
USER 10001:10001
EXPOSE 8080
HEALTHCHECK --interval=5s --timeout=4s --start-period=40s --retries=12 \
    CMD ["bash", "-ec", "exec 3<>/dev/tcp/127.0.0.1/8080; printf 'GET /auth/user HTTP/1.0\\r\\nHost: localhost\\r\\n\\r\\n' >&3; read -r protocol status rest <&3; test \"$status\" = 401"]
ENTRYPOINT ["java", "-jar", "/app/api.jar"]
