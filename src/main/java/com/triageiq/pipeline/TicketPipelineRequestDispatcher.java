package com.triageiq.pipeline;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import java.util.concurrent.Executor;

@Component
public class TicketPipelineRequestDispatcher {
    private static final Logger log =
            LoggerFactory.getLogger(TicketPipelineRequestDispatcher.class);

    private final TicketPipelineRequestQueue requestQueue;
    private final TicketPipeline ticketPipeline;
    private final Executor executor;

    public TicketPipelineRequestDispatcher(
            TicketPipelineRequestQueue requestQueue,
            TicketPipeline ticketPipeline,
            @Qualifier("ticketPipelineExecutor") Executor executor) {
        this.requestQueue = requestQueue;
        this.ticketPipeline = ticketPipeline;
        this.executor = executor;
    }

    @Scheduled(fixedDelayString = "${triageiq.pipeline.poll-interval:1000}")
    public void dispatchNext() {
        requestQueue.claimNext().ifPresent(request -> {
            try {
                executor.execute(() -> process(request));
            } catch (RuntimeException exception) {
                log.warn("Ticket pipeline request could not be dispatched (type={})",
                        exception.getClass().getSimpleName());
                requestQueue.fail(
                        request.requestId(), exception.getClass().getSimpleName());
            }
        });
    }

    private void process(TicketPipelineRequestQueue.ClaimedRequest request) {
        try {
            ticketPipeline.process(request.tenantId(), request.ticketId());
            requestQueue.complete(request.requestId());
        } catch (RuntimeException exception) {
            log.warn("Ticket pipeline request failed (type={})",
                    exception.getClass().getSimpleName());
            requestQueue.fail(
                    request.requestId(), exception.getClass().getSimpleName());
        }
    }
}
