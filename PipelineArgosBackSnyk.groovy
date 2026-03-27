pipeline {
    agent any

    environment {
        SNYK_TOKEN = credentials('snyk-token')
        VERSION_BASE = "1.0.0"
        PROJECT_NAME = 'ARGOS-Backend'
        DOCKER_USER = credentials('DOCKER_USER')
        DOCKER_PASSWORD = credentials('DOCKER_PASSWORD')
    }

    tools {
        jdk 'java-11'
        gradle 'gradle-7'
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
                            url: 'https://urlgit/proyecto.git',
                            credentialsId: 'deployuser'
                        ]]
                    ])

                    GIT_COMMIT_FULL = gitInfo.GIT_COMMIT
                    GIT_COMMIT_SHORT = gitInfo.GIT_COMMIT.take(7)
                    VERSION = "${VERSION_BASE}-${GIT_COMMIT_SHORT}"

                    echo ''
                    echo '╔════════════════════════════════╗'
                    echo '      🚀 BUILD ARGOS BACKEND      '
                    echo "      Versión final: ${VERSION}    "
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
                        sed -i 's|maven { url "https://urlgit.com/proyecto/repository/maven-public/" }|mavenCentral()|g' src/BackEnd/build.gradle
            
                        # Mostrar cambios
                        tail -n 10 src/BackEnd/build.gradle
                        '''
                    }
                }
            }
            
            
            

        stage('Build Backend') {
            steps {
                dir('src/BackEnd') {
                    sh '''
                        ./gradlew clean build -x test
                    '''
                }
            }
        }

        stage('Snyk Security Scan SCA & SAST') {
            steps {
                dir('src/BackEnd') {
                    sh '''
                        ./gradlew dependencies > dependencies.txt
                        npm install -g snyk || true

                        # Autenticación Snyk
                        snyk auth $SNYK_TOKEN

                        # Escaneo de dependencias Java/Groovy (SCA)
                        snyk test --all-projects --severity-threshold=high || true

                        # Publicar proyecto en Snyk
                        snyk monitor --all-projects
                    '''
                }
            }
        }

        stage('Snyk Container - Docker Image') {
            steps {
                script {
                    def dockerImage = "registry.com/proyecto/argos/backend:${VERSION}"
                    sh """
                        docker login registry.com -u $DOCKER_USER -p $DOCKER_PASSWORD
                        snyk auth $SNYK_TOKEN
                        snyk container test ${dockerImage} || true
                        snyk container monitor ${dockerImage} --project-name=$PROJECT_NAME
                    """
                }
            }
        }

        stage('Review Snyk Report') {
            steps {
                script {
                    def snykReportFile = 'src/BackEnd/snyk-report.json'
                    if (fileExists(snykReportFile)) {
                        def snykReport = readJSON file: snykReportFile
                        def issues = snykReport.vulnerabilities?.size() ?: 0
                        echo "🔎 Vulnerabilities found: ${issues}"
                        if (issues > 0) {
                            echo "⚠️ Failing build due to detected vulnerabilities"
                            error("Build failed by Snyk policy")
                        }
                    } else {
                        echo "⚠️ No Snyk JSON report found"
                    }
                }
            }
        }
    }

    post {
        always {
            echo "Pipeline terminado — Limpieza de entorno"
        }
    }
}
