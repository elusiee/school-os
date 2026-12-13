package com.empuci.school_mgt_system.modules.admin.entity.websitecms;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "cms_nav_items")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CmsNavItem {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 100)
    private String label;

    @Column(nullable = false, length = 500)
    private String url;

    @Column(nullable = false, length = 20)
    private String target;

    @Column(name = "order_idx", nullable = false)
    private Integer orderIdx;

    @Column(name = "parent_id")
    private UUID parentId;

    @Column(nullable = false)
    private Boolean visible;
}
