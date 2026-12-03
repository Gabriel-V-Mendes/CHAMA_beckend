# ==============================================================================
# Stage 1: Build da aplicação com Maven Wrapper e JDK 25
# ==============================================================================
FROM eclipse-temurin:25-jdk AS builder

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
# Stage 2: Runtime mínimo com JRE 25, JAR somente leitura e usuário não-root (OWASP)
# ==============================================================================
FROM eclipse-temurin:25-jre AS runtime

WORKDIR /app

RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system chama \
    && useradd --system --gid chama --home-dir /app --shell /sbin/nologin chama

# JAR pertence a root:chama com permissão 440 (usuário runtime não pode sobrescrever o binário)
COPY --from=builder --chown=root:chama /workspace/app.jar /app/app.jar
RUN chmod 440 /app/app.jar

USER chama

EXPOSE 8080

HEALTHCHECK --interval=15s --timeout=5s --start-period=30s --retries=5 \
    CMD sh -c 'curl -fsS "http://localhost:${SERVER_PORT:-8080}/health/live"' || exit 1

ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]
