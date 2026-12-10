def call(Map config = [:]) {

    pipeline {
        agent any

        tools {
            jdk 'JDK21'
            maven 'Maven3'
        }

        environment {
            IMAGE_NAME = "${config.imageName ?: 'sample-microservice'}"
            IMAGE_TAG = "${BUILD_NUMBER}"
        }

        stages {

            stage('Checkout') {
                steps {
                    checkout scm
                }
            }

            stage('Maven Compilation') {
                steps {
                    sh 'mvn -B clean compile 2>&1 | tee -a build.log'
                }
            }

            stage('JUnit Tests') {
                steps {
                    sh 'mvn -B test 2>&1 | tee -a build.log'
                }
            }

            stage('Maven Package') {
                steps {
                    sh 'mvn -B package -DskipTests 2>&1 | tee -a build.log'
                }
            }

            stage('SonarQube Analysis') {
                steps {
                    withSonarQubeEnv('SonarQube') {
                        sh 'mvn -B org.sonarsource.scanner.maven:sonar-maven-plugin:5.0.0.4389:sonar -Dsonar.projectKey=sample-microservice -DskipTests 2>&1 | tee -a build.log'
                    }
                }
            }

            stage('Quality Gate') {
                steps {
                    timeout(time: 5, unit: 'MINUTES') {
                        waitForQualityGate abortPipeline: true
                    }
                }
            }

            stage('Docker Image Build') {
                steps {
                    sh 'docker build -t ${IMAGE_NAME}:${IMAGE_TAG} . 2>&1 | tee -a build.log'
                }
            }
        }

        post {
            success {
                slackSend(
                    channel: '#jenkins',
                    color: 'good',
                    message: "SUCCESS: ${JOB_NAME} #${BUILD_NUMBER}"
                )
            }

            failure {
                slackSend(
                    channel: '#jenkins',
                    color: 'danger',
                    message: "FAILED: ${JOB_NAME} #${BUILD_NUMBER}"
                )
            }
            unstable {
                slackSend(
                    channel: '#jenkins', 
                    color: 'warning',
                    message: "UNSTABLE: ${JOB_NAME} #${BUILD_NUMBER}"
                )
            }
            always {
                junit testResults: '**/target/surefire-reports/*.xml',
                      allowEmptyResults: true

                archiveArtifacts artifacts: 'build.log',
                                 allowEmptyArchive: true
            }
        }
    }
}
