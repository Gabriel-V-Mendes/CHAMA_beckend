# ==============================================================================
# Stage 1: Build da aplicação com Maven Wrapper e JDK 25
# ==============================================================================
FROM eclipse-temurin:25-jdk-alpine AS builder

WORKDIR /workspace

# Copia primeiro os arquivos de build para aproveitar cache de camadas das dependências
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw dependency:go-offline -B

# Copia o código-fonte e empacota o JAR executável (testes rodam no CI / ./mvnw verify)
COPY src/ src/
RUN ./mvnw package -DskipTests -B \
    && cp target/chama-backend-*.jar /workspace/app.jar

# ==============================================================================
# Stage 2: Runtime Alpine mínimo com JRE 25, JAVA_OPTS e usuário não-root (OWASP)
# ==============================================================================
FROM eclipse-temurin:25-jre-alpine AS runtime

WORKDIR /app

RUN apk upgrade --no-cache \
    && addgroup -g 10001 -S chama \
    && adduser -u 10001 -S -G chama -h /app -s /sbin/nologin chama

# JAR pertence a root:chama (GID 10001) com permissão 440 (usuário runtime não pode sobrescrever o binário)
COPY --from=builder --chown=root:10001 /workspace/app.jar /app/app.jar
RUN chmod 440 /app/app.jar

USER 10001:10001

EXPOSE 8080

# Limite de heap para containers com pouca RAM (512MB-1GB), sobrescrevível via -e JAVA_OPTS=...
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75.0"

HEALTHCHECK --interval=15s --timeout=5s --start-period=30s --retries=5 \
    CMD ["sh", "-c", "wget -q -O /dev/null \"http://127.0.0.1:${SERVER_PORT:-8080}/health/live\" || exit 1"]

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
