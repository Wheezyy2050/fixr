package io.reflectoring.demo.photo;

import io.reflectoring.demo.job.Job;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface JobPhotoRepository extends JpaRepository<JobPhoto, Long> {

    List<JobPhoto> findByJobOrderByCreatedAtAscIdAsc(Job job);

    long countByJobAndKind(Job job, JobPhotoKind kind);

    Optional<JobPhoto> findByIdAndJob(Long id, Job job);
}
