FROM eclipse-temurin:17-jre

LABEL org.opencontainers.image.source="https://github.com/harshk160/Limen"

RUN groupadd --system limen \
    && useradd --system --gid limen --no-create-home limen

WORKDIR /app
COPY --chown=limen:limen MobileApp/server/build/install/server/ /app/
RUN chmod +x /app/bin/server

ENV PORT=8080
ENV JAVA_OPTS="-XX:MaxRAMPercentage=70"
EXPOSE 8080

USER limen
CMD ["/app/bin/server"]
