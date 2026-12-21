rootProject.name = "mergeguard-inputgen"

// 입력 검증은 판정 모듈(backend)의 파서를 그대로 쓴다. backend는 고치지 않는다.
includeBuild("../backend")
