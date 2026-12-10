package com.studywork.repository;

import com.studywork.entity.StudyPlanItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface StudyPlanItemRepository extends JpaRepository<StudyPlanItem, UUID> {

    List<StudyPlanItem> findByStudyPlanId(UUID studyPlanId);
}
