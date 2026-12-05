/*
 * Copyright (c) 2026 Scenic Route Systems LLC. All rights reserved.
 */

package com.impactupgrade.nucleus.entity;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.LinkedList;
import java.util.List;

@Entity
@Table(name = "core_job")
public class Job {

  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "job_id_generator")
  // allocationSize must match the DB sequence's increment (1); Hibernate's default of 50 fails validation at startup
  @SequenceGenerator(name = "job_id_generator", sequenceName = "core_job_id_seq", initialValue = 1, allocationSize = 1)
  public Long id;

  @Column(name = "trace_id")
  public String traceId;

  @Enumerated(EnumType.STRING)
  @Column(name = "job_type")
  public JobType jobType;

  @Column(name = "started_by")
  public String startedBy;

  @Column(name = "job_name")
  public String jobName;

  @Column(name = "originating_platform")
  public String originatingPlatform;

  @ManyToOne(fetch = FetchType.EAGER)
  @JoinColumn(name = "organization_id")
  public Organization org;

  @Column(name = "status")
  @Enumerated(EnumType.STRING)
  public JobStatus status;

  @Column(name = "started_at")
  public Instant startedAt;

  @Column(name = "ended_at")
  public Instant endedAt;

  @ElementCollection
  @CollectionTable(name = "job_logs", joinColumns = @JoinColumn(name = "job_id", referencedColumnName = "id"))
  @Column(name = "log")
  public List<String> logs = new LinkedList<>();

}
