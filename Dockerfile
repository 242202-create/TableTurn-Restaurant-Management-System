# ---- build ----
FROM eclipse-temurin:17-jdk AS build
WORKDIR /app
COPY src ./src
RUN mkdir out && javac -encoding UTF-8 -d out src/main/java/tableturn/*.java

# ---- run ----
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /app/out ./out
COPY web ./web
# Persistent data (menu, orders, customers) lives here. Attach a disk/volume mounted at /data.
ENV TT_DATA_DIR=/data
RUN mkdir -p /data
EXPOSE 8080
# The app reads the PORT environment variable that the hosting service provides.
CMD ["java", "-Xmx300m", "-cp", "out", "tableturn.Main"]
