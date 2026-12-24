# Homebrew 포뮬러 초안. 아직 어디에도 올리지 않았다.
# 쓰려면: (1) 저장소를 공개로 바꾸고 v<판> 태그로 Release를 만든다.
#         (2) 아래 url 의 판과 sha256 을 Release의 mergeguard-<판>.tar.gz.sha256 값으로 바꾼다.
#         (3) 이 파일을 mergeguard-dev/homebrew-tap 저장소의 Formula/mergeguard.rb 로 올린다.
#         그러면 `brew install mergeguard-dev/tap/mergeguard` 로 설치된다.
# 갱신은 packaging/homebrew/update-formula.sh <판> <sha256> 로 한다.
class Mergeguard < Formula
  desc "Find feature conflicts between two branches before merging, by running four versions"
  homepage "https://github.com/mergeguard-dev/MergeGuard"
  url "https://github.com/mergeguard-dev/MergeGuard/releases/download/v0.13.1/mergeguard-0.13.1.tar.gz"
  sha256 "9cf7430c89de75b7be4f3726c4bbaf733355ced739cec0a086294e71d7bfdf62"
  license "MIT"

  depends_on "openjdk@21"

  def install
    libexec.install Dir["*"]
    # 설치본의 명령은 PATH 의 java 를 쓴다. Homebrew 의 openjdk@21 은 PATH 에 없으므로 앞에 붙여 준다.
    (bin/"mergeguard").write_env_script libexec/"bin/mergeguard",
      PATH: "#{Formula["openjdk@21"].opt_bin}:$PATH"
  end

  def caveats
    <<~EOS
      점검할 때 각 버전을 격리해 실행하려면 Docker가 켜져 있어야 합니다.
      시작: mergeguard start   (브라우저에서 http://127.0.0.1:8080)
      등록한 프로젝트와 실행 기록은 ~/.mergeguard 에 둡니다.
    EOS
  end

  test do
    assert_match version.to_s, shell_output("#{bin}/mergeguard version")
  end
end
