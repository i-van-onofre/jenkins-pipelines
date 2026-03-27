#!groovy
pipeline {
    agent any
    environment {
        DOCKER_IMAGE_NAME = 'https://urlgit.com/proyecto/argos'
        DOCKER_IMAGE_TAG = ''
        VERSION = ''
        VERSION_BASE = '1.0.53'
        GIT_COMMIT_SHORT = ''
        AMBIENTE = 'test'
        SONAR_TOKEN = credentials('sonarqube-token') 
    }

    tools {
        
        jdk 'java-17'
        nodejs 'node-16'
    }

    stages {

        stage('Clone Git Repository') {
            steps {
                script {
                    def gitInfo = checkout([
                        $class: 'GitSCM',
                        branches: [[name: 'fix/flujo-traspasos']],
                        userRemoteConfigs: [[
                            url: 'https://urlgit.com/proyecto.git',
                            credentialsId: 'deployuser'
                        ]]
                    ])

                    GIT_COMMIT_FULL = gitInfo.GIT_COMMIT
                    GIT_COMMIT_SHORT = gitInfo.GIT_COMMIT.take(7)
                    VERSION = "${VERSION_BASE}-${GIT_COMMIT_SHORT}"
                    echo ''
                    echo '╔════════════════════════════════╗'
                    echo '      🚀 BUILD ARGOS FRONTEND     '
                    echo "      Versión final: ${VERSION}    "
                    echo '╚════════════════════════════════╝'
                    echo ''

                    sh 'pwd && ls -la src/FrontEnd || true'
                }
            }
        }

        stage('SonarQube Analysis Frontend') {
            steps {
                script {
                    dir('src/FrontEnd') {
                        withSonarQubeEnv('sonarqube-server') {
                            sh """
                                npm install
                                npx sonar-scanner \
                                  -Dsonar.projectKey=argos-frontend-2 \
                                  -Dsonar.projectName="ARGOS Frontend" \
                                  -Dsonar.sources=. \
                                  -Dsonar.exclusions=node_modules/**,dist/**,.nuxt/** \
                                  -Dsonar.javascript.lcov.reportPaths=coverage/lcov.info \
                                  -Dsonar.host.url=${env.SONAR_HOST_URL} \
                                  -Dsonar.login=${SONAR_TOKEN}
                            """
                        }
                    }
                }
            }
        }

stage('Quality Gate') {
    steps {
        timeout(time: 5, unit: 'MINUTES') {
            script {
                def qg = waitForQualityGate()
                echo "Quality Gate status: ${qg.status}"
                if (qg.status != 'OK') {
                    error("🚨 Quality Gate failed: ${qg.status}")
                }
            }
        }
    }
}
    }

    post {
        always {
            echo ' [*] > Limpieza posterior al pipeline '
        }
    }
}
