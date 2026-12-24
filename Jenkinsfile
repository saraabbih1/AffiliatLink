pipeline {
    agent any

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