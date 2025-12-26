package com.example.contact_crawler.service;

import com.example.contact_crawler.crawler.CrawlResult;
import com.example.contact_crawler.crawler.SimpleCrawler;
import com.example.contact_crawler.dto.CrawlJobResponse;
import com.example.contact_crawler.exception.NotFoundException;
import com.example.contact_crawler.mapper.CrawlJobMapper;
import com.example.contact_crawler.model.CrawlJob;
import com.example.contact_crawler.model.JobStatus;
import com.example.contact_crawler.repository.CrawlJobRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.concurrent.ExecutorService;

@Service
@RequiredArgsConstructor
public class CrawlService {

    private final CrawlJobRepository repository;
    private final ExecutorService crawlExecutor;

    private static final int MAX_RUNNING_JOBS = 2;

    /* =========================
       CREATE
       ========================= */
    public CrawlJobResponse createJob(String seedUrls) {
        CrawlJob job = new CrawlJob();
        job.setCreatedAt(LocalDateTime.now());
        job.setStatus(JobStatus.QUEUED);
        job.setProgress(0);
        job.setSeedUrls(seedUrls);

        CrawlJob saved = repository.save(job);
        tryStartNextJob();

        return CrawlJobMapper.toResponse(saved);
    }

    /* =========================
       READ
       ========================= */
    public CrawlJobResponse getJob(Long id) {
        return repository.findById(id)
                .map(CrawlJobMapper::toResponse)
                .orElseThrow(() ->
                        new NotFoundException("Crawl job not found: " + id)
                );
    }

    public Page<CrawlJobResponse> getJobs(int page, int size) {
        return repository.findAllByOrderByCreatedAtDesc(
                PageRequest.of(page, size)
        ).map(CrawlJobMapper::toResponse);
    }

    /* =========================
       PROCESS
       ========================= */
    void processJob(Long jobId) {
        try {
            CrawlJob job = repository.findById(jobId).orElseThrow();

            if (job.getStatus() != JobStatus.QUEUED) {
                return;
            }

            job.setStatus(JobStatus.RUNNING);
            job.setStartedAt(LocalDateTime.now());
            job.setProgress(0);
            repository.save(job);

            SimpleCrawler crawler = new SimpleCrawler();

            String[] urls = job.getSeedUrls().split(",");
            int total = urls.length;
            int processed = 0;

            for (String url : urls) {

                job = repository.findById(jobId).orElseThrow();
                if (job.getStatus() == JobStatus.CANCELLED) {
                    return;
                }

                CrawlResult result = crawler.crawl(url.trim());

                System.out.println("Crawled: " + url);
                System.out.println("Links: " + result.links().size());
                System.out.println("Emails: " + result.emails());
                System.out.println("Phones: " + result.phones());

                processed++;
                job.setProgress((processed * 100) / total);
                repository.save(job);
            }

            job = repository.findById(jobId).orElseThrow();
            job.setStatus(JobStatus.DONE);
            job.setFinishedAt(LocalDateTime.now());
            job.setProgress(100);
            repository.save(job);

        } catch (Exception e) {
            CrawlJob job = repository.findById(jobId).orElse(null);
            if (job != null) {
                job.setStatus(JobStatus.FAILED);
                job.setFinishedAt(LocalDateTime.now());
                repository.save(job);
            }
        } finally {
            tryStartNextJob();
        }
    }

    /* =========================
       QUEUE MANAGEMENT
       ========================= */
    private synchronized void tryStartNextJob() {
        long runningCount = repository.countByStatus(JobStatus.RUNNING);
        if (runningCount >= MAX_RUNNING_JOBS) {
            return;
        }

        repository.findFirstByStatusOrderByCreatedAtAsc(JobStatus.QUEUED)
                .ifPresent(job ->
                        crawlExecutor.submit(() -> processJob(job.getId()))
                );
    }

    /* =========================
       CANCEL
       ========================= */
    public CrawlJobResponse cancelJob(Long id) {
        CrawlJob job = repository.findById(id)
                .orElseThrow(() -> new NotFoundException("Crawl job not found: " + id));

        if (job.getStatus() == JobStatus.DONE || job.getStatus() == JobStatus.FAILED) {
            throw new IllegalStateException(
                    "Cannot cancel job in status " + job.getStatus()
            );
        }

        job.setStatus(JobStatus.CANCELLED);
        job.setFinishedAt(LocalDateTime.now());
        repository.save(job);

        return CrawlJobMapper.toResponse(job);
    }

    /* =========================
       RETRY
       ========================= */
    public CrawlJobResponse retryJob(Long id) {
        CrawlJob job = repository.findById(id)
                .orElseThrow(() -> new NotFoundException("Crawl job not found: " + id));

        if (job.getStatus() != JobStatus.FAILED) {
            throw new IllegalStateException(
                    "Retry allowed only for FAILED jobs, current status: " + job.getStatus()
            );
        }

        job.setStatus(JobStatus.QUEUED);
        job.setStartedAt(null);
        job.setFinishedAt(null);
        job.setProgress(0);

        repository.save(job);
        tryStartNextJob();

        return CrawlJobMapper.toResponse(job);
    }
}
