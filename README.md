# kbot

A small Telegram bot written in Go with [cobra](https://github.com/spf13/cobra) and [telebot v4](https://gopkg.in/telebot.v4).

**Try it:** [t.me/dtkbotedu_bot](https://t.me/dtkbotedu_bot)

## What it does

| You send | Kbot answers |
|---|---|
| `/start` | greeting and the list of commands |
| `/help` | the list of commands |
| `/version` | the bot version, e.g. `kbot v1.1.0` |
| `/ping` | `pong` |
| `/uptime` | how long the bot has been running, e.g. `Up for 2h 5m (kbot v1.1.0)` |
| `hello`, `hi`, `привіт` | a greeting with the version |
| `?` | the list of commands |
| any other text | echoes it back: `You said: …` |
| a photo | its size in pixels |
| a sticker | its emoji |
| a file | its name and size |
| a voice message | its duration |
| a location | its coordinates |

## Install

You need Go 1.22+ and a bot token from [@BotFather](https://t.me/BotFather) (`/newbot`).

```bash
git clone https://github.com/exxmanster/kbot.git
cd kbot
make build              # or: go build -o kbot .
```

## Run

The token is read from the `TELE_TOKEN` environment variable. `read -s` keeps it out of your shell history:

```bash
read -s TELE_TOKEN && export TELE_TOKEN
./kbot start
```

Other commands:

```bash
./kbot version          # print the version
./kbot --help           # list commands
make test               # run unit tests
```

## Build for other platforms

Go cross-compiles, so every binary is built natively on any machine, without QEMU or Rosetta:

| Command | Result |
|---|---|
| `make linux` | `dist/kbot-linux-amd64` |
| `make arm` | `dist/kbot-linux-arm64` |
| `make macos` | `dist/kbot-darwin-arm64` (Apple Silicon) |
| `make windows` | `dist/kbot-windows-amd64.exe` |

Any other pair works too: `make build TARGETOS=linux TARGETARCH=386`.

## Docker image

The [CI/CD workflow](#cicd) publishes images to GitHub Container Registry:
[`ghcr.io/exxmanster/kbot`](https://github.com/exxmanster/kbot/pkgs/container/kbot). Release v1.1.0 is also on
Docker Hub as [`exxman/kbot`](https://hub.docker.com/r/exxman/kbot). The [Dockerfile](Dockerfile) builds with the
Go image from Quay (`quay.io/projectquay/golang`) and follows the [cross-compilation](https://docs.docker.com/build/building/multi-platform/#cross-compilation) pattern:
the build stage runs on the host's own platform and Go compiles for the target one, so the binary
in the image is native for the target.

```bash
make image              # image for the platform of this Docker host, e.g. linux/arm64 on an Apple Silicon Mac
make image-linux        # linux/amd64
make image-arm          # linux/arm64, runs natively on Apple Silicon Macs
make image-windows      # windows/amd64 on a nanoserver base, see the note below
make push               # push the image to ghcr.io (after docker login ghcr.io)
make clean              # remove binaries and the image (docker rmi)
```

Tags are `<version>-<os>-<arch>`, where the version is the last release tag and the commit, for example
`ghcr.io/exxmanster/kbot:v1.1.0-a1b2c3d-linux-amd64`. Run the bot from an image:

```bash
docker run --rm -e TELE_TOKEN ghcr.io/exxmanster/kbot:v1.1.0-a1b2c3d-linux-amd64
```

All targets use plain `docker build --platform <os>/<arch>`, no buildx. The Windows image can be built
on Linux or macOS, but only a Docker engine with the containerd image store can keep it (the default
since Docker Engine 29; in Docker Desktop: Settings → General → "Use containerd for pulling and storing
images"). Push it with `make push IMAGE_OS=windows IMAGE_ARCH=amd64` and run it on a Windows host in
Windows containers mode.

## CI/CD

Every push to the `develop` branch goes through the [workflow](.github/workflows/cicd.yaml) on GitHub Actions,
and [ArgoCD](https://argo-cd.readthedocs.io) deploys the result to Kubernetes:

```mermaid
flowchart LR
    dev([Developer]) -- git push --> develop[(develop branch)]
    develop -- push event --> ci
    subgraph actions [GitHub Actions]
        ci[CI: make test, build the linux/amd64 image] --> cd[CD: write the new tag to helm/values.yaml]
    end
    ci -- docker push --> ghcr[(ghcr.io/exxmanster/kbot)]
    cd -- git push --> develop
    argocd[ArgoCD] -- watches helm/ --> develop
    argocd -- syncs the Helm chart --> k8s[Kubernetes: Deployment kbot]
    ghcr -- image pull --> k8s
    k8s -- long polling --> tg([Telegram])
```

1. **CI** runs the unit tests, builds the image for `linux/amd64` and pushes it to ghcr.io with the built-in
   `GITHUB_TOKEN`. The tag is `<last release tag>-<commit>`, for example `v1.1.0-a1b2c3d`.
2. **CD** writes this tag to `image.tag` in [helm/values.yaml](helm/values.yaml) and commits the change to
   `develop`. A push made with `GITHUB_TOKEN` does not start the workflow again.
3. **ArgoCD** watches `helm/` in `develop`. It notices the new commit within three minutes, renders the chart
   and replaces the bot's Pod with one that runs the new image.

On the very first run GitHub created the package `ghcr.io/exxmanster/kbot` and linked it to this repository,
but refused the push itself with `denied`. Re-running the failed job pushed the image. The package is public,
like the repository.

To deploy the bot with ArgoCD, create the namespace and the Secret with the token, then add the
[Application](argocd/kbot.yaml):

```bash
kubectl create namespace kbot
read -s TELE_TOKEN      # paste the token and press Enter, it is not shown
kubectl create secret generic kbot -n kbot --from-literal=token="$TELE_TOKEN"
kubectl apply -f argocd/kbot.yaml
```

## Jenkins

[pipeline/jenkins.groovy](pipeline/jenkins.groovy) is a declarative Jenkins pipeline for a parameterized
multi-platform build. A developer picks the platform in **Build with Parameters** or keeps the defaults:

| Parameter | What it does | Default |
|---|---|---|
| `OS` | target OS: `linux`, `darwin` or `windows` | `linux` |
| `ARCH` | target architecture: `amd64` or `arm64` | `amd64` |
| `SKIP_TESTS` | skips `make test` | off |
| `SKIP_LINT` | skips `make lint` (`go vet`) | off |
| `PUSH` | pushes the linux image to ghcr.io | off |

![Build with Parameters](pipeline/jenkins-job.png)

The stages are Clone, Lint, Test, Build, Image and Push. Build cross-compiles `dist/kbot-<os>-<arch>` for any
pair and archives it in Jenkins. Image builds the container image for `linux` and runs it once to print the
version. Push needs a "Username with password" credential with the id `ghcr`: a GitHub user and a token with
the `write:packages` scope.

![Stage View: linux/amd64, linux/arm64, darwin/arm64 and windows/amd64 without tests](pipeline/jenkins-stages.png)

The job runs on the Jenkins controller itself (`agent any`), so the controller needs git, Go, make and the
Docker CLI. [pipeline/jenkins/Dockerfile](pipeline/jenkins/Dockerfile) adds them to the official Jenkins image,
together with the Pipeline, Git and Stage View plugins. Images are built by the Docker engine of the host
through its socket:

```bash
docker build -t kbot-jenkins pipeline/jenkins
docker run -d --name jenkins -p 127.0.0.1:8080:8080 \
  -v jenkins_home:/var/jenkins_home \
  -v /var/run/docker.sock:/var/run/docker.sock --group-add 0 \
  kbot-jenkins
```

This Jenkins has no setup wizard and no login, and it controls the Docker engine of the host, so keep it on
`127.0.0.1` of your own machine. `--group-add 0` gives the `jenkins` user the group of the Docker socket, which
is `root` in Docker Desktop. On a Linux host use the group of the socket there:
`--group-add $(stat -c %g /var/run/docker.sock)`.

Open http://localhost:8080, create a **Pipeline** item and choose **Pipeline script from SCM**, **Git**, the
repository `https://github.com/exxmanster/kbot.git`, the branch `*/main` and the script path
`pipeline/jenkins.groovy`. The first build runs with the defaults and registers the parameters, after it the
job offers **Build with Parameters**.

![Pipeline script from SCM](pipeline/jenkins-pipeline.png)

## GitLab CI

[.gitlab-ci.yml](.gitlab-ci.yml) is the Jenkins pipeline migrated to GitLab. It runs in the copy of this
repository on GitLab.com, [gitlab.com/exxmanster/kbot](https://gitlab.com/exxmanster/kbot): **Build > Pipelines >
Run pipeline** shows the same parameters as a form, and a push runs the pipeline with the defaults.

| Jenkins (`pipeline/jenkins.groovy`) | GitLab CI (`.gitlab-ci.yml`) |
|---|---|
| `parameters`: `choice` and `booleanParam` | `variables` with `options` and `description`: the **Run pipeline** form |
| `agent any`: the controller with Go, make and the Docker CLI | an `image` for every job, on the GitLab.com runners |
| the Docker engine of the host through its socket | the Docker-in-Docker service `docker:29-dind` |
| `stage` with `when { expression { ... } }` | `stages` and jobs with `rules: - if:` |
| `checkout scm` | the runner clones the repository; `GIT_DEPTH: 0` keeps the tags for `git describe` |
| `archiveArtifacts` | `artifacts: paths:`; the image goes to the push job as `image.tar` |
| the credential `ghcr` with `withCredentials` | `CI_REGISTRY_USER` and `CI_REGISTRY_PASSWORD`, which GitLab gives every job |
| `post { cleanup { make clean } }` | nothing: every job starts in a new container |
| the Stage View plugin | the pipeline graph, built in |

Push publishes the linux image to the container registry of the GitLab project,
`registry.gitlab.com/exxmanster/kbot`.

## Kubernetes

Every [release](https://github.com/exxmanster/kbot/releases) includes a [Helm](https://helm.sh) chart.
The bot reads its token from a Secret, so create the Secret first:

```bash
read -s TELE_TOKEN      # paste the token and press Enter, it is not shown
kubectl create secret generic kbot --from-literal=token="$TELE_TOKEN"
helm install kbot https://github.com/exxmanster/kbot/releases/download/v1.1.0/kbot-0.1.0.tgz
```

Check that the bot has started, then write to it in Telegram:

```bash
kubectl logs deployment/kbot      # kbot v1.1.0 started as @your_bot
```

The chart from this release runs the `amd64` image from Docker Hub by default. On `arm64` nodes, for example
in a local cluster on an Apple Silicon Mac, add `--set image.arch=arm64`. All settings of the current chart
are in [helm/values.yaml](helm/values.yaml).

Remove the bot with `helm uninstall kbot` and `kubectl delete secret kbot`.

## Project layout

```
main.go          entry point
cmd/root.go      root cobra command
cmd/kbot.go      `kbot start`: creates the bot and registers handlers
cmd/reply.go     reply logic for text, help text, command menu
cmd/version.go   `kbot version`, set at build time via -ldflags
Makefile         build, cross-builds, images, tests
Dockerfile       multi-platform image: Linux on scratch, Windows on nanoserver
helm/            Helm chart for Kubernetes
argocd/          ArgoCD Application that deploys the chart from develop
.github/         CI/CD workflow for GitHub Actions
pipeline/        Jenkins pipeline and the Jenkins image that runs it
.gitlab-ci.yml   the same pipeline for GitLab CI
```
