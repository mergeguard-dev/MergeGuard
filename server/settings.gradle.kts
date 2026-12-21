rootProject.name = "mergeguard-server"

// 입력 검사에 판정 모듈의 파서를 그대로 쓴다. backend는 고치지 않는다.
includeBuild("../backend")
// 입력 중복 판단은 평가에 쓰는 가져오기 코드(inputgen)와 같은 기준을 쓴다.
includeBuild("../inputgen")
