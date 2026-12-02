package com.charitychain.chain.gateway;

/**
 * 链上调用失败。
 *
 * <p>错误分类直接决定调度器的处置（文档 4.5.5）：</p>
 * <ul>
 *   <li>{@link Type#TRANSIENT}：网络抖动、超时等瞬时故障 → 指数退避重试；</li>
 *   <li>{@link Type#PERMANENT}：{@code InsufficientBalance}/{@code NotOperator} 等
 *       重试必然再失败的错误 → 不重试，直接 DEAD 或标记业务失败。</li>
 * </ul>
 */
public class ChainCallException extends RuntimeException {

    private final Type type;

    public ChainCallException(Type type, String message) {
        super(message);
        this.type = type;
    }

    public Type getType() {
        return type;
    }

    public enum Type {
        /** 瞬时故障：重试有效。 */
        TRANSIENT,
        /** 永久失败：重试无意义。 */
        PERMANENT
    }
}
