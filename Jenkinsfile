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
			steps {
				script {
					def credentialsId = env.SSH_PUBLISH_CREDENTIALS_ID?.trim()
					if (!credentialsId) {
						error('Set SSH_PUBLISH_CREDENTIALS_ID to the Jenkins SSH credential ID')
					}
					if (!env.SSH_PUBLISH_DESTINATION?.trim()) {
						error('Set SSH_PUBLISH_DESTINATION to an scp destination such as user@host:/path/')
					}
					sshagent(credentials: [credentialsId]) {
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
