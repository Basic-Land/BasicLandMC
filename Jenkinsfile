def runGradleTask(String task) {
	if (isUnix()) {
		sh 'chmod +x ./gradlew'
		sh "./gradlew ${task}"
	} else {
		bat ".\\gradlew.bat ${task}"
	}
}

pipeline {
	agent any

	options {
		timestamps()
	}

	stages {
	    stage('build') {
			steps {
				script {
				    sh 'rm -rf basiclandmc-server/build/libs'
					runGradleTask('applyAllPatches')
					runGradleTask('basiclandmc-server:createPaperclipJar')
					runGradleTask('publishAllPublicationsToLocalRepository')
				}
			}
	    }
		stage('publish over SSH') {
			environment {
				SSH_PUBLISH_DESTINATION = credentials('SSH_PUBLISH_DESTINATION')
			}
			steps {
				script {
					if (!env.SSH_PUBLISH_DESTINATION?.trim()) {
						error('SSH_PUBLISH_DESTINATION must contain an scp destination such as user@host:/path/')
					}
					sshagent(credentials: ['SSH_PUBLISH_CREDENTIALS_ID']) {
						runGradleTask('publishToSsh')
					}
				}
			}
		}
	}

	post {
		always {
			archiveArtifacts artifacts: 'basiclandmc-server/build/libs/basiclandmc-paperclip-*.jar', fingerprint: true
		}
	}
}
