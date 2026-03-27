#!groovy
pipeline {
    agent any

    environment {
        DOCKER_IMAGE_NAME = 'registry.com/proyecto/argos-backend'
        VERSION_BASE = '1.0.53'
        GIT_COMMIT_SHORT = ''
        SONAR_TOKEN = credentials('sonarqube-token')
        AMBIENTE = 'test'
    }

    tools {
        jdk 'java-11'
        gradle 'gradle-7'
    }

    stages {

        stage('Clone Git Repository') {
            steps {
                script {
                    def gitInfo = checkout([
                        $class: 'GitSCM',
                        branches: [[name: 'fix/flujo-traspasos']],
                        userRemoteConfigs: [[
                            url: 'https://urlgit/proyecto.git',
                            credentialsId: 'deployuser'
                        ]]
                    ])

                    GIT_COMMIT_SHORT = gitInfo.GIT_COMMIT.take(7)
                    VERSION = "${VERSION_BASE}-${GIT_COMMIT_SHORT}"

                    echo ''
                    echo '╔════════════════════════════════╗'
                    echo '     🚀 BUILD ARGOS BACKEND      '
                    echo "     Versión final: ${VERSION}"
                    echo '╚════════════════════════════════╝'
                    echo ''

                    sh 'pwd && ls -la src/BackEnd || true'
                }
            }
        }
        stage('Force Maven Central') {
                steps {
                    script {
                        sh '''
                        # Hacer backup
                        cp src/BackEnd/build.gradle src/BackEnd/build.gradle.bak
            
                        # Reemplazar repositorio interno por Maven Central
                        sed -i 's|maven { url "https://urlgit.com/proyecto/maven-public/" }|mavenCentral()|g' src/BackEnd/build.gradle
            
                        # Mostrar cambios
                        tail -n 10 src/BackEnd/build.gradle
                        '''
                    }
                }
            }
            
            
        stage('Add SourceSets to build.gradle') {
            steps {
                script {
                    dir('src/BackEnd') {
                        sh '''
                        # Hacer backup
                        cp build.gradle build.gradle.bak

                        # Agregar sourceSets si no existen
                        grep -q "sourceSets {" build.gradle || cat <<EOT >> build.gradle

                            sourceSets {
                                main {
                                    groovy {
                                        srcDirs += ['src/main/groovy']
                                    }
                                    java {
                                        srcDirs += ['src/main/java']
                                    }
                                }
                            }
                            EOT
                        '''
                    }
                }
            }
        }


        stage('Build Backend') {
            steps {
                dir('src/BackEnd') {
                            sh '''

                            cat build.gradle
                            java -version
                            ./gradlew clean build -x test
                            '''
                }
            }
        }

        stage('SonarQube Analysis Backend') {
            steps {
                script {
                    dir('src/BackEnd') {
                        withSonarQubeEnv('sonarqube-server') {
                            sh """
                                    
                                ./gradlew clean sonarqube \
                                    -Dsonar.projectKey=argos-backend-2 \
                                    -Dsonar.projectName="ARGOS Backend groovy" \
                                    -Dsonar.sources=src/main/groovy \
                                    -Dsonar.exclusions=**/build/**,**/out/**,**/*.gradle,**/settings.gradle \
                                    -Dsonar.host.url=${SONAR_HOST_URL} \
                                    -Dsonar.login=${SONAR_TOKEN} \
                                    --stacktrace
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
