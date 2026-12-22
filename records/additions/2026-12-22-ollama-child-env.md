# 2026-12-22 받아 온 Ollama에도 AI 키 넘기지 않기

- 서버가 받아 켜는 `ollama serve`도 서버의 환경 변수를 물려받았다. 실행기와 연결 시험처럼 ChildEnv로 MERGEGUARD_AI_*와 AI 키 환경 변수를 지운 뒤 켠다.
