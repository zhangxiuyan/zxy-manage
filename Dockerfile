# Build stage
FROM maven:3.9-eclipse-temurin-17-alpine AS build
WORKDIR /build
COPY pom.xml .
RUN mvn dependency:go-offline -B
COPY src ./src
RUN mvn clean package -DskipTests -B && \
    cp target/zxy-manage.jar /build/app.jar

# Runtime stage
FROM eclipse-temurin:17-jre-alpine

MAINTAINER zhangxiuyan

ENV TZ=Asia/Shanghai
RUN apk --no-cache add tzdata && ln -snf /usr/share/zoneinfo/$TZ /etc/localtime && echo $TZ > /etc/timezone

EXPOSE 10010

WORKDIR /opt/software

COPY --from=build /build/app.jar app.jar

ENV JAVA_OPTS="-Xmx512m -Xms512m -Djava.security.egd=file:/dev/./urandom"

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]