FROM registry.cn-hangzhou.aliyuncs.com/dockerhub_mirror/mysql-server:8.0.32

MAINTAINER frame(wangiegie@gmail.com)

ENV TZ=Asia/Shanghai
ENV LANG C.UTF-8

RUN ln -sf /usr/share/zoneinfo/$TZ /etc/localtime && echo $TZ > /etc/timezone

COPY ./1schema.sql /docker-entrypoint-initdb.d

COPY ./2framex.sql /docker-entrypoint-initdb.d

COPY ./3framex_flow.sql /docker-entrypoint-initdb.d

COPY ./4framex_job.sql /docker-entrypoint-initdb.d

COPY ./5framex_mp.sql /docker-entrypoint-initdb.d

COPY ./6framex_config.sql /docker-entrypoint-initdb.d

COPY ./7framex_pay.sql /docker-entrypoint-initdb.d

COPY ./8framex_codegen.sql /docker-entrypoint-initdb.d

COPY ./9framex_ai.sql /docker-entrypoint-initdb.d

COPY ./99framex_bi.sql /docker-entrypoint-initdb.d

COPY ./999framex_app.sql /docker-entrypoint-initdb.d

# 微服务版本可以注释掉下面这行
COPY ./0framex_boot.sql /docker-entrypoint-initdb.d
