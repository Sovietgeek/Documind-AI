FROM eclipse-temurin:21-jre-alpine
RUN apk add --no-cache tesseract-ocr tesseract-ocr-data-eng font-dejavu
ENV OMP_THREAD_LIMIT=1 DOCUMIND_OCR=true
RUN addgroup -S app && adduser -S -G app app && mkdir -p /app/uploads && chown app:app /app/uploads
WORKDIR /app
COPY target/documind-*.jar app.jar
USER app
EXPOSE 8080
ENTRYPOINT ["java","-jar","app.jar"]
