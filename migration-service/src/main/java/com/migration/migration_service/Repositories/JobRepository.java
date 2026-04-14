package com.migration.migration_service.Repositories;

import com.migration.migration_service.entities.Job;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface JobRepository extends JpaRepository<Job, UUID> {}
