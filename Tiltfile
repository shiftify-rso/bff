# Loaded by the infra Tiltfile with SERVICES=bff (and staff for real data).
k8s_yaml(helm('deploy/chart', name='bff', namespace='shiftify-dev', values=['deploy/chart/values-dev.yaml']))
local_resource('bff-jar', 'bash ./gradlew bootJar',
               deps=['build.gradle.kts', 'settings.gradle.kts', 'gradle', 'gradlew', 'contracts', 'src/main'],
               labels=['bff'], allow_parallel=True)
docker_build('shiftify/bff', '.', target='dev', only=['Dockerfile', 'build/libs/bff-0.1.0-SNAPSHOT.jar'])
k8s_resource('bff', labels=['bff'],
             resource_deps=['bff-jar', 'realm-shiftify-dev', 'gateway'],
             objects=['bff:httproute:shiftify-dev', 'bff-jwt:securitypolicy:shiftify-dev'])
