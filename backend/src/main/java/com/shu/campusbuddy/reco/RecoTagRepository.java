package com.shu.campusbuddy.reco;

import com.shu.campusbuddy.activity.ActivityTagLink;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Read-only view of module B's activity-to-tag links. Module C never writes this table; it only
 * needs the tag vectors for similarity and the document frequency of each tag.
 */
public interface RecoTagRepository extends JpaRepository<ActivityTagLink, ActivityTagLink.Key> {

  List<ActivityTagLink> findByActivityIdInOrderByActivityIdAscSortNoAsc(Collection<Long> activityIds);

  @Query("select l.activityId from ActivityTagLink l where l.tagId in :tagIds")
  List<Long> findActivityIdsByTagIds(@Param("tagIds") Collection<Long> tagIds);

  @Query("select l.tagId, count(l) from ActivityTagLink l group by l.tagId")
  List<Object[]> tagFrequency();
}
