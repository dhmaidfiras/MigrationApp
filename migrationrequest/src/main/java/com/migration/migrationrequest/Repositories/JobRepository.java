package com.migration.migrationrequest.Repositories;

import com.migration.migrationrequest.entities.Job;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface JobRepository extends JpaRepository<Job, UUID> {}
