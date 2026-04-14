FROM ubuntu:22.04

RUN apt-get update && apt-get install -y \
    wget curl unzip lib32gcc-s1 libssl-dev \
    && rm -rf /var/lib/apt/lists/*

COPY VMware-ovftool-*.zip /tmp/ovftool.zip

RUN unzip /tmp/ovftool.zip -d /opt/ && \
    rm /tmp/ovftool.zip

# Add ovftool to PATH
ENV PATH="/opt/ovftool:${PATH}"

ENTRYPOINT ["ovftool"]