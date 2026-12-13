package cl.duoc.tickets.dto;

/** Resultado del endpoint que consume la cola 1. */
public record ConsumeResult(int processed, int duplicated, int failedSentToQueue2, long remainingInQueue1) {
}
