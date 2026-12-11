FROM eclipse-temurin:17-jdk-alpine

WORKDIR /app

COPY src ./src
COPY frontend ./frontend

RUN mkdir -p out data && javac -d out $(find src -name '*.java')

ENV HEADLESS=true
EXPOSE 8765

CMD ["java", "-cp", "out", "studyquiz.Main"]
