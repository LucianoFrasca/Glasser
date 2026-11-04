# Imagen del backend de Glasser. Se construye desde backend/: docker build -t glasser-backend .
# Las imágenes base van fijadas por digest: para actualizarlas ver "Imagen Docker" en README.md.
# No lleva secretos: JWT_SECRET, DB_* y el resto se pasan como variables de entorno al correr.

# Etapa 1: compila con el wrapper de Maven (sin tests: la suite corre en CI, no en la imagen).
FROM eclipse-temurin:21-jdk@sha256:ebfbb18d11ff163ee83b21258acf12248af48d22a0fdfdc68fa1a1516c05976a AS build
WORKDIR /app
COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN ./mvnw -q -B dependency:go-offline
COPY src src
RUN ./mvnw -q -B -DskipTests package && mv target/glasser-backend-*.jar app.jar

# Etapa 2: solo el JRE y el jar, con un usuario sin privilegios.
FROM eclipse-temurin:21-jre@sha256:0b99b3376fbb50dbf9c0af8535fdd5b8eb0d3fdfc8b1e4967f383b6919f6901a
RUN groupadd --system glasser && useradd --system --gid glasser --no-create-home glasser \
 && mkdir -p /data/fotos-progreso && chown -R glasser:glasser /data
WORKDIR /app
COPY --from=build --chown=glasser:glasser /app/app.jar app.jar

# Las fotos de progreso van a un volumen (dato de salud: no se bake en la imagen). Swagger apagado.
ENV PROGRESO_DIRECTORIO=/data/fotos-progreso \
    OPENAPI_ENABLED=false
VOLUME /data/fotos-progreso
USER glasser
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
