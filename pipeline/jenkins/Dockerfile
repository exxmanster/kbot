# Jenkins that is also the build agent of pipeline/jenkins.groovy ("agent any" runs on the controller).
# It adds Go, make and the Docker CLI with buildx to the official image. Images are built by the
# Docker engine of the host through its mounted socket. See "Jenkins" in the README.
FROM quay.io/projectquay/golang:1.27 AS go
FROM docker:29-cli AS docker

FROM jenkins/jenkins:lts-jdk21
USER root
RUN apt-get update \
 && apt-get install -y --no-install-recommends make \
 && rm -rf /var/lib/apt/lists/*
COPY --from=go /usr/local/go /usr/local/go
COPY --from=docker /usr/local/bin/docker /usr/local/bin/docker
COPY --from=docker /usr/local/libexec/docker/cli-plugins/docker-buildx /usr/local/libexec/docker/cli-plugins/docker-buildx
ENV PATH="/usr/local/go/bin:${PATH}"

USER jenkins
# Pipeline, Git and Stage View with their dependencies, resolved for this Jenkins version.
COPY plugins.txt /usr/share/jenkins/ref/plugins.txt
RUN jenkins-plugin-cli --plugin-file /usr/share/jenkins/ref/plugins.txt
# No setup wizard and no login: only for a local Jenkins that listens on 127.0.0.1.
ENV JAVA_OPTS="-Djenkins.install.runSetupWizard=false"
