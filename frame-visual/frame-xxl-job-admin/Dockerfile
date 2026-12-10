FROM registry.cn-hangzhou.aliyuncs.com/dockerhub_mirror/java:21-anolis

MAINTAINER wangiegie@gmail.com

ENV TZ=Asia/Shanghai
ENV LANG C.UTF-8
ENV JAVA_OPTS="-Xms128m -Xmx256m -Djava.security.egd=file:/dev/./urandom"

RUN ln -sf /usr/share/zoneinfo/$TZ /etc/localtime && echo $TZ > /etc/timezone

RUN mkdir -p /frame-xxl-job-admin

WORKDIR /frame-xxl-job-admin

EXPOSE 9080

ADD ./target/frame-xxl-job-admin.jar ./

CMD sleep 120;java $JAVA_OPTS -jar frame-xxl-job-admin.jar
