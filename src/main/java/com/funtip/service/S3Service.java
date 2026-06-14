package com.funtip.service;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import lombok.extern.slf4j.Slf4j;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.ServerSideEncryption;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
/**
 * Stores invoice PDFs in S3.
 *
 * Folder structure:
 *   invoices/2025/04/FT-2025-04-00042.pdf
 *
 * Cost reality at your scale:
 *   1000 streamers × 100KB = 100MB/month stored
 *   S3 Standard: $0.023/GB → ~$0.002/month (literally ₹0.17)
 *   GET requests for downloads: $0.0004 per 1000 → negligible
 *
 * Maven dependency:
 *   <dependency>
 *     <groupId>software.amazon.awssdk</groupId>
 *     <artifactId>s3</artifactId>
 *     <version>2.25.0</version>
 *   </dependency>
 *
 * AWS credentials via environment variables (recommended):
 *   AWS_ACCESS_KEY_ID, AWS_SECRET_ACCESS_KEY, AWS_REGION
 * Or use IAM role if deployed on EC2/ECS (best practice — no keys needed).
 */
@Slf4j
@Service
public class S3Service {

    private final S3Client s3Client;

    @Value("${aws.s3.bucket}")
    private String bucket;

    @Value("${aws.s3.region:ap-south-1}")
    private String region;

    public S3Service(S3Client s3Client) {
        this.s3Client = s3Client;
    }
    
    @Value("${aws.access.key.id}")
    private String accessKey;

    @Value("${aws.secret.access.key}")
    private String secretKey;

    /**
     * Upload invoice PDF to S3.
     * Returns the S3 key (path) — store this in the invoice record.
     */
    public String uploadInvoicePdf(String invoiceNumber, int year, int month, byte[] pdfBytes) {
        String key = buildS3Key(invoiceNumber, year, month);

        PutObjectRequest request = PutObjectRequest.builder()
                .bucket(bucket)
                .key(key)
                .contentType("application/pdf")
                .contentDisposition("inline; filename=\"" + invoiceNumber + ".pdf\"")
                // Private — only accessible via presigned URL or your backend
                .serverSideEncryption(ServerSideEncryption.AES256)
                .build();

        s3Client.putObject(request, RequestBody.fromBytes(pdfBytes));
        log.info("Uploaded PDF to s3://{}/{} ({} KB)", bucket, key, pdfBytes.length / 1024);
        return key;
    }

    /**
     * Download PDF bytes from S3 (for email attachment or re-download).
     */
    public byte[] downloadInvoicePdf(String s3Key) {
        GetObjectRequest request = GetObjectRequest.builder()
                .bucket(bucket)
                .key(s3Key)
                .build();

        byte[] bytes = s3Client.getObjectAsBytes(request).asByteArray();
        log.info("Downloaded PDF from s3://{}/{} ({} KB)", bucket, s3Key, bytes.length / 1024);
        return bytes;
    }

    /**
     * Generate a presigned URL valid for 1 hour — use this for streamer
     * dashboard "Download Invoice" button. Never expose the S3 key directly.
     */
    public String generatePresignedDownloadUrl(String s3Key) {
        try {
            AwsBasicCredentials credentials = AwsBasicCredentials.create(accessKey, secretKey);

            S3Presigner presigner = S3Presigner.builder()
                    .region(Region.of(region))
                    .credentialsProvider(StaticCredentialsProvider.create(credentials)) // ✅ FIX
                    .build();

            GetObjectPresignRequest presignRequest =
                    GetObjectPresignRequest.builder()
                            .signatureDuration(Duration.ofHours(1))
                            .getObjectRequest(r -> r.bucket(bucket).key(s3Key))
                            .build();

            String url = presigner.presignGetObject(presignRequest).url().toString();
            presigner.close();
            return url;

        } catch (Exception e) {
            log.error("Failed to generate presigned URL for key {}", s3Key, e);
            throw new RuntimeException("Could not generate download URL", e);
        }
    }

    /**
     * Delete a PDF (e.g. if invoice is cancelled/waived).
     */
    public void deleteInvoicePdf(String s3Key) {
        s3Client.deleteObject(DeleteObjectRequest.builder()
                .bucket(bucket)
                .key(s3Key)
                .build());
        log.info("Deleted PDF s3://{}/{}", bucket, s3Key);
    }

    // ── Helpers ───────────────────────────────────────────────

    private String buildS3Key(String invoiceNumber, int year, int month) {
        // invoices/2025/04/FT-2025-04-00042.pdf
        return String.format("invoices/%d/%02d/%s.pdf", year, month, invoiceNumber);
    }
}