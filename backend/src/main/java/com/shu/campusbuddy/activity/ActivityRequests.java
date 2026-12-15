package com.shu.campusbuddy.activity;

import java.util.List;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import static com.shu.campusbuddy.activity.ActivityModel.*;

final class ActivityRequests {
  private ActivityRequests() {}

  record Write(
      @NotBlank @Size(min = 2, max = 40) String title, @NotNull Type type,
      @NotNull @Size(min = 1, max = 5) List<@NotNull @Min(1) Integer> tagIds,
      @NotNull @Size(max = 2000) String description, @NotNull Campus campus,
      @NotBlank @Size(max = 40) String place, @Size(max = 80) String placeNote,
      @NotNull String startTime, @NotNull String endTime, @NotNull String enrollDeadline,
      @NotNull @Min(2) Integer minNum, @NotNull @Min(2) @Max(20) Integer maxNum,
      @NotNull List<@NotNull @Size(max = 512) String> imageUrls, Boolean needConfirm,
      @NotNull Status status) {}

  record Offline(@Size(max = 200) String reason) {}
  record Enroll(@NotNull @Size(max = 200) String applyMsg) {}
  record Review(@NotNull Audit action, @Size(max = 200) String reason) {}
  record Sign(@NotBlank @Size(max = 256) String token) {}
  record Finish(@NotNull @Size(min = 1, max = 20) List<@NotNull @jakarta.validation.Valid Attendance> records) {}
  record Attendance(@NotNull @Min(1) Long userId, @NotNull Boolean present) {}
}
