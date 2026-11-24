package com.empuci.school_mgt_system.modules.legal.repository;

import com.empuci.school_mgt_system.modules.legal.entity.LegalSetting;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LegalSettingRepository extends JpaRepository<LegalSetting, String> {

    List<LegalSetting> findAllByOrderBySettingKeyAsc();
}
