FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY review.jar /app/review.jar
USER 10001
ENTRYPOINT ["java","-Xmx192m","-XX:+UseSerialGC","-XX:ActiveProcessorCount=1","-jar","review.jar"]
