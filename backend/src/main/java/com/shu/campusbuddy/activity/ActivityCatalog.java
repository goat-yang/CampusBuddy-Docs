package com.shu.campusbuddy.activity;

import com.shu.campusbuddy.common.ApiException;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.shu.campusbuddy.activity.ActivityModel.Type;

@Service
class ActivityCatalog {
  private final JdbcClient db;

  ActivityCatalog(JdbcClient db) {
    this.db = db;
  }

  List<Category> categories(boolean includeDisabled) {
    var actor = ActivityAccess.current();
    if (includeDisabled && !ActivityAccess.admin(actor)) {
      throw ApiException.forbidden("只有管理员可维护分类", null);
    }
    return db.sql("""
        SELECT type,display_name,enabled,sort_no FROM t_activity_category WHERE enabled=TRUE OR :all=TRUE
        ORDER BY sort_no,type
        """).param("all", includeDisabled).query((rs, row) -> new Category(Type.valueOf(rs.getString("type")),
            rs.getString("display_name"), rs.getBoolean("enabled"), rs.getInt("sort_no"))).list();
  }

  List<Tag> tags() {
    ActivityAccess.current();
    return db.sql("SELECT id,name,category FROM t_tag WHERE deleted=FALSE ORDER BY category,name,id")
        .query((rs, row) -> new Tag(rs.getInt("id"), rs.getString("name"), rs.getString("category"))).list();
  }

  @Transactional
  public Category configure(Type type, String name, boolean enabled, int sort) {
    if (!ActivityAccess.admin(ActivityAccess.current())) {
      throw ApiException.forbidden("只有管理员可维护分类", null);
    }
    if (name == null || name.isBlank() || name.length() > 40 || sort < 0) {
      throw ApiException.bad("category", "分类名称须为 1–40 字，排序须为非负数");
    }
    db.sql("UPDATE t_activity_category SET display_name=:name,enabled=:enabled,sort_no=:sort WHERE type=:type")
        .param("name", name).param("enabled", enabled).param("sort", sort).param("type", type.name()).update();
    return new Category(type, name, enabled, sort);
  }

  void requireEnabled(Type type) {
    boolean enabled = db.sql("SELECT enabled FROM t_activity_category WHERE type=:type")
        .param("type", type.name()).query(Boolean.class).optional().orElse(false);
    if (!enabled) {
      throw ApiException.bad("type", "分类已停用");
    }
  }

  record Category(Type type, String displayName, boolean enabled, int sortNo) {}
  record Tag(int id, String name, String category) {}
}
