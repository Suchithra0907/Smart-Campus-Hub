FROM eclipse-temurin:21-jdk

WORKDIR /app

COPY backend.java .
COPY frontend.html .

RUN javac backend.java

EXPOSE 8080

CMD ["java", "backend"]