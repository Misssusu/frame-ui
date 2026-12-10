FROM registry.cn-hangzhou.aliyuncs.com/dockerhub_mirror/java:21-anolis

MAINTAINER wangiegie@gmail.com

ENV TZ=Asia/Shanghai
ENV LANG C.UTF-8
ENV JAVA_OPTS="-Xms512m -Xmx1024m -Djava.security.egd=file:/dev/./urandom"

RUN ln -sf /usr/share/zoneinfo/$TZ /etc/localtime && echo $TZ > /etc/timezone

# 安装中文字体（解决词云中文显示问题）
RUN yum install -y wqy-microhei-fonts && yum clean all

RUN mkdir -p /frame-knowledge

WORKDIR /frame-knowledge

EXPOSE 9010

ADD ./target/frame-aigc-biz.jar ./

CMD sleep 60;java $JAVA_OPTS -jar frame-aigc-biz.jar