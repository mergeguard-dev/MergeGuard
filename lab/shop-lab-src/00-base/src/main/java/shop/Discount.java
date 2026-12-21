package shop;

/** 할인 기능. 기능 브랜치가 구현체를 하나씩 추가한다. */
public interface Discount {
    /** MergeGuard에 보고할 기능 이름. */
    String feature();
}
