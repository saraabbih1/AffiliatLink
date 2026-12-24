pipeline {
    agent any

    options {
        disableConcurrentBuilds()
    }

    environment {
        IMAGE_NAME = 'sarraabbih/affiliatelink'
    }

    stages {
        stage('Build') {
            steps {
                sh 'sh ./mvnw clean compile'
            }
        }

        stage('Tests et verification') {
            steps {
                sh 'sh ./mvnw verify'
            }
        }

        stage('Docker Build') {
            steps {
                sh 'docker build --platform linux/amd64 -t "$IMAGE_NAME:ci-$BUILD_NUMBER" .'
            }
        }

        stage('Docker Push') {
            steps {
                withCredentials([
                    usernamePassword(
                        credentialsId: 'dockerhub-credentials',
                        usernameVariable: 'DOCKER_USER',
                        passwordVariable: 'DOCKER_TOKEN'
                    )
                ]) {
                    sh '''
                        set +x
                        set -eu

                        export DOCKER_CONFIG=$(mktemp -d)
                        trap 'rm -rf "$DOCKER_CONFIG"' EXIT

                        printf '%s' "$DOCKER_TOKEN" | docker login -u "$DOCKER_USER" --password-stdin

                        docker push "$IMAGE_NAME:ci-$BUILD_NUMBER"

                        docker logout
                    '''
                }
            }
        }
    }

    post {
        success {
            echo 'Pipeline CI reussie !'
        }

        failure {
            echo 'Pipeline CI echouee !'
        }
    }
}