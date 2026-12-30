ARG VERSION=latest
FROM eclipse-temurin:17-jre
ARG VERSION
ARG REVISION=unknown
ARG SOURCE=unknown
WORKDIR /app
COPY server/app/build/libs/server.jar app.jar

ENV PORT=8080
ENV HOST=0.0.0.0
EXPOSE 8080

LABEL version="${VERSION}" \
      org.opencontainers.image.version="${VERSION}" \
      org.opencontainers.image.revision="${REVISION}" \
      org.opencontainers.image.source="${SOURCE}"
ENTRYPOINT ["java", "-jar", "app.jar"]
