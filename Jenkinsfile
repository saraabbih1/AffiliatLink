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

        stage('Deploy to AWS') {
            steps {
                sshagent(credentials: ['aws-ssh-credentials']) {
                    withCredentials([
                        string(
                            credentialsId: 'aws-host',
                            variable: 'AWS_HOST'
                        ),
                        string(
                            credentialsId: 'aws-known-hosts',
                            variable: 'AWS_KNOWN_HOSTS'
                        )
                    ]) {
                        sh '''
                            set +x
                            set -eu

                            KNOWN=$(mktemp)
                            trap 'rm -f "$KNOWN"' EXIT

                            printf '%s\\n' "$AWS_KNOWN_HOSTS" > "$KNOWN"

                            bash -n deployment/deploy.sh

                            ssh \
                                -o BatchMode=yes \
                                -o ConnectTimeout=15 \
                                -o StrictHostKeyChecking=yes \
                                -o UserKnownHostsFile="$KNOWN" \
                                "ubuntu@$AWS_HOST" \
                                "bash -s -- ci-$BUILD_NUMBER" \
                                < deployment/deploy.sh
                        '''
                    }
                }
            }
        }
    }

    post {
        always {
            junit testResults: 'target/surefire-reports/TEST-*.xml,target/failsafe-reports/TEST-*.xml',
                  allowEmptyResults: true
        }

        success {
            recordCoverage(
                tools: [[
                    parser: 'JACOCO',
                    pattern: 'target/site/jacoco/jacoco.xml'
                ]]
            )

            archiveArtifacts artifacts: 'target/*.jar',
                             fingerprint: true

            echo 'Pipeline CI/CD reussie !'
        }

        failure {
            echo 'Pipeline CI/CD echouee !'
        }
    }
}