package com.agencecolis.media.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.CORSConfiguration;
import software.amazon.awssdk.services.s3.model.CORSRule;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.s3.model.HeadBucketRequest;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import software.amazon.awssdk.services.s3.model.PutBucketCorsRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;

@Slf4j
@Component
@RequiredArgsConstructor
public class BucketInitializer implements ApplicationRunner {

    private final S3Client r2Client;
    private final R2Properties properties;

    @Override
    public void run(ApplicationArguments args) {
        String bucket = properties.bucket();
        try {
            r2Client.headBucket(HeadBucketRequest.builder().bucket(bucket).build());
            allowBrowserUploads(bucket);
        } catch (NoSuchBucketException ex) {
            createBucket(bucket);
        } catch (S3Exception ex) {
            if (ex.statusCode() == 404) {
                createBucket(bucket);
            } else {
                log.warn("Unable to verify R2 bucket {}: {}", bucket, ex.getMessage());
            }
        } catch (RuntimeException ex) {
            log.warn("R2 unavailable at startup (bucket {}): {}", bucket, ex.getMessage());
        }
    }

    private void createBucket(String bucket) {
        try {
            r2Client.createBucket(CreateBucketRequest.builder().bucket(bucket).build());
            log.info("Created R2 bucket {}", bucket);
            allowBrowserUploads(bucket);
        } catch (RuntimeException ex) {
            log.warn("Unable to create R2 bucket {}: {}", bucket, ex.getMessage());
        }
    }

    private void allowBrowserUploads(String bucket) {
        try {
            r2Client.putBucketCors(PutBucketCorsRequest.builder()
                    .bucket(bucket)
                    .corsConfiguration(CORSConfiguration.builder()
                            .corsRules(CORSRule.builder()
                                    .allowedOrigins("*")
                                    .allowedMethods("GET", "PUT", "HEAD")
                                    .allowedHeaders("*")
                                    .exposeHeaders("ETag")
                                    .build())
                            .build())
                    .build());
        } catch (RuntimeException ex) {
            log.warn("Unable to open bucket {} to browser uploads: {}", bucket, ex.getMessage());
        }
    }
}
