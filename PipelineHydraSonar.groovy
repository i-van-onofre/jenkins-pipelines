pipeline {
    agent any

    environment {
        GIT_REPO = 'https://urlgit.com/proyecto.git'
        BRANCH = 'feat/octano-despachos'
        VERSION_BASE = '1.0.53'
        SONAR_TOKEN = credentials('sonarqube-token')
        AMBIENTE = 'test'
    }

    tools {
        jdk 'java-11'          
        gradle 'gradle-7'      
        nodejs 'node-18'       
    }

    stages {

        stage('Clone Git Repository') {
            steps {
                script {
                    def gitInfo = checkout([
                        $class: 'GitSCM',
                        branches: [[name: BRANCH]],
                        userRemoteConfigs: [[
                            url: GIT_REPO,
                            credentialsId: 'deployuser'
                        ]]
                    ])

                    GIT_COMMIT_SHORT = gitInfo.GIT_COMMIT.take(7)
                    VERSION = "${VERSION_BASE}-${GIT_COMMIT_SHORT}"

                    echo "Building Grails Backend - Version: ${VERSION}"
                }
            }
        }

        stage('Prepare Build') {
            steps {
                dir('src/eess') {
                    sh '''
                        java -version
                        chmod +777 ./gradlew
                        ./gradlew -v
                    '''
                }
            }
        }

        stage('Build Grails App') {
            steps {
                dir('src/eess') {
                    sh '''
                        # Limpiar y compilar
                        ./gradlew clean assemble -x test
                    '''
                }
            }
        }

        stage('SonarQube Analysis') {
            steps {
                script {
                    dir('src/eess') {
                        withSonarQubeEnv('sonarqube-server') {
                            sh '''
                                ./gradlew sonarqube \
                                    -Dsonar.projectKey=hydra \
                                    -Dsonar.projectName="HYD" \
                                    -Dsonar.sources=grails-app,src/main/groovy \
                                    -Dsonar.exclusions=**/build/**,**/out/**,**/*.gradle,**/settings.gradle \
                                    -Dsonar.host.url=${SONAR_HOST_URL} \
                                    -Dsonar.login=${SONAR_TOKEN}
                            '''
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
            echo '[*] > Limpieza posterior al pipeline'
        }
    }
}
