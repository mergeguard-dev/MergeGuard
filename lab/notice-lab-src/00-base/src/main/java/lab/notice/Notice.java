package lab.notice;

/** 공지 한 건. department는 학과 코드, title은 키워드 검색 대상. */
public record Notice(String id, String department, String title) {
}
