// Parameterized multi-platform build of kbot for Jenkins.
//
// Create a Pipeline job with "Pipeline script from SCM" that reads this file from the repository.
// The job runs on the Jenkins controller itself (agent any), so the controller needs git, Go, make
// and the Docker CLI: pipeline/jenkins/Dockerfile builds such a Jenkins. A developer picks the target
// platform in "Build with Parameters" or keeps the defaults (linux/amd64).
pipeline {
    agent any

    parameters {
        choice(name: 'OS', choices: ['linux', 'darwin', 'windows'], description: 'Target operating system')
        choice(name: 'ARCH', choices: ['amd64', 'arm64'], description: 'Target architecture')
        booleanParam(name: 'SKIP_TESTS', defaultValue: false, description: 'Skip running tests')
        booleanParam(name: 'SKIP_LINT', defaultValue: false, description: 'Skip running linter')
        booleanParam(name: 'PUSH', defaultValue: false, description: 'Push the linux image to ghcr.io (needs the ghcr credential)')
    }

    options {
        skipDefaultCheckout(true)
        disableConcurrentBuilds()
        buildDiscarder(logRotator(numToKeepStr: '20'))
    }

    environment {
        // The Makefile reads the target platform of the binary and of the image from these variables.
        TARGETOS   = "${params.OS}"
        TARGETARCH = "${params.ARCH}"
        IMAGE_OS   = "${params.OS}"
        IMAGE_ARCH = "${params.ARCH}"
        BINARY     = "dist/kbot-${params.OS}-${params.ARCH}${params.OS == 'windows' ? '.exe' : ''}"
    }

    stages {
        stage('Clone') {
            steps {
                checkout scm
                sh 'git describe --tags --always && go version && docker version --format "Docker {{.Server.Version}}"'
            }
        }

        stage('Lint') {
            when { expression { !params.SKIP_LINT } }
            steps {
                sh 'make lint'
            }
        }

        stage('Test') {
            when { expression { !params.SKIP_TESTS } }
            steps {
                sh 'make test'
            }
        }

        stage('Build') {
            steps {
                echo "Building ${env.BINARY}"
                sh 'make build OUT="$BINARY"'
                archiveArtifacts artifacts: 'dist/*', fingerprint: true
            }
        }

        // Images are built only for Linux, the OS of the Kubernetes nodes. The smoke test runs
        // the new image; an image for another architecture runs under emulation.
        stage('Image') {
            when { expression { params.OS == 'linux' } }
            steps {
                sh 'make image'
                sh 'docker run --rm --platform "$IMAGE_OS/$IMAGE_ARCH" "$(make -s image-tag)" version'
            }
        }

        // Needs a "Username with password" credential with the id ghcr: a GitHub user and a token
        // with the write:packages scope.
        stage('Push') {
            when { expression { params.PUSH && params.OS == 'linux' } }
            steps {
                withCredentials([usernamePassword(credentialsId: 'ghcr', usernameVariable: 'GHCR_USER', passwordVariable: 'GHCR_TOKEN')]) {
                    sh 'echo "$GHCR_TOKEN" | docker login ghcr.io -u "$GHCR_USER" --password-stdin'
                    sh 'make push'
                }
            }
            post {
                always {
                    sh 'docker logout ghcr.io'
                }
            }
        }
    }

    post {
        cleanup {
            // The binaries are archived by now; remove them and the image from the Docker host.
            sh 'make clean'
        }
    }
}
