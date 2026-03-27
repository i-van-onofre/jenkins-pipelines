pipeline {
    agent any

    environment {
        SNYK_TOKEN = credentials('snyk-token')
        VERSION_BASE = "1.0.0" 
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


        stage('Snyk Security Scan') {
            steps {
                dir('src/FrontEnd') {
                    sh '''
                        rm -rf node_modules package-lock.json
                        npm cache clean --force
                        
                rm -rf node_modules package-lock.json
                npm cache clean --force
                npm install --legacy-peer-deps
                        npm install -g snyk
                        snyk auth ${SNYK_TOKEN}
                        snyk test --json > snyk-report.json || true
                        snyk monitor --project-name="ARGOS-Frontend"
                    '''
                }
            }
        }

        stage('Review Report') {
            steps {
                script {
                    def snykReport = readJSON file: 'src/FrontEnd/snyk-report.json'
                    def issues = snykReport.vulnerabilities?.size() ?: 0
                    echo "🔎 Vulnerabilities found: ${issues}"

                    if (issues > 0) {
                        echo "⚠️ Failing build due to detected vulnerabilities"
                        error("Build failed by Snyk policy")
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
