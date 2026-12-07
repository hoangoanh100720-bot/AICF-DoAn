package vn.aicf.mobile.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import vn.aicf.mobile.domain.AppSetting;

public interface AppSettingRepository extends JpaRepository<AppSetting, String> {
}
