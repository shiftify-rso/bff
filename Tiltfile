# Loaded by the infra Tiltfile with SERVICES=bff (and staff, availability, schedule, rules for real data).
k8s_yaml(helm('chart', name='bff', namespace='shiftify-dev', values=['chart/values-dev.yaml']))
local_resource('bff-jar', 'bash ./gradlew bootJar',
               deps=['build.gradle.kts', 'settings.gradle.kts', 'gradle', 'gradlew', 'contracts', 'src/main'],
               labels=['bff'], allow_parallel=True)
docker_build('shiftify/bff', '.', only=['Dockerfile', 'build/libs/bff-0.1.0-SNAPSHOT.jar'])
k8s_resource('bff', labels=['bff'],
             resource_deps=['bff-jar', 'realm-shiftify-dev', 'gateway'],
             objects=['bff:httproute:shiftify-dev', 'bff-jwt:securitypolicy:shiftify-dev'])
