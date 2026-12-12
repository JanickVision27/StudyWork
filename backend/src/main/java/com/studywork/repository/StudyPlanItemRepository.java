package com.studywork.repository;

import com.studywork.entity.StudyPlanItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StudyPlanItemRepository extends JpaRepository<StudyPlanItem, UUID> {

    List<StudyPlanItem> findByStudyPlanId(UUID studyPlanId);

    @Query("select case when count(i) > 0 then true else false end from StudyPlanItem i "
            + "where i.studyTask.id = :taskId and i.studyPlan.id <> :planId")
    boolean existsForAnotherPlan(@Param("taskId") UUID taskId, @Param("planId") UUID planId);
}
