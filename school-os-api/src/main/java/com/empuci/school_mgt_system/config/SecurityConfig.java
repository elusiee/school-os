package com.empuci.school_mgt_system.config;

import com.empuci.school_mgt_system.security.JwtAuthenticationFilter;
import com.empuci.school_mgt_system.security.RestAccessDeniedHandler;
import com.empuci.school_mgt_system.security.RestAuthenticationEntryPoint;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.security.autoconfigure.actuate.web.servlet.EndpointRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfigurationSource;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final SecurityProperties securityProperties;
    private final RestAuthenticationEntryPoint restAuthenticationEntryPoint;
    private final RestAccessDeniedHandler restAccessDeniedHandler;
    private final CorsConfigurationSource corsConfigurationSource;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter,
                          SecurityProperties securityProperties,
                          RestAuthenticationEntryPoint restAuthenticationEntryPoint,
                          RestAccessDeniedHandler restAccessDeniedHandler,
                          CorsConfigurationSource corsConfigurationSource) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.securityProperties = securityProperties;
        this.restAuthenticationEntryPoint = restAuthenticationEntryPoint;
        this.restAccessDeniedHandler = restAccessDeniedHandler;
        this.corsConfigurationSource = corsConfigurationSource;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                .headers(headers -> headers
                        .contentSecurityPolicy(csp -> csp
                                .policyDirectives(
                                        "frame-ancestors " + securityProperties.frameAncestors()
                                )
                        )
                )
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // School logo for the login screen (public, GET only)
                        .requestMatchers(HttpMethod.GET, "/{schoolSlug}/api/v1/auth/branding/logo").permitAll()
                        // Email verification callback resolves its own organization from the slug.
                        .requestMatchers(HttpMethod.GET, "/{schoolSlug}/api/v1/auth/verify-email").permitAll()
                        // Resending a verification link resolves its own organization from the slug.
                        .requestMatchers(HttpMethod.POST, "/{schoolSlug}/api/v1/auth/resend-verification").permitAll()
                        // Public schedule views: GET-only and governed by per-branch visibility flags.
                        .requestMatchers(HttpMethod.GET,
                                "/{schoolSlug}/api/v1/public/timetable",
                                "/{schoolSlug}/api/v1/public/assessments").permitAll()
                        .requestMatchers("/{schoolSlug}/api/v1/public/assessment-device-client/**").permitAll()
                        .requestMatchers("/{schoolSlug}/api/v1/public/assessment-attempts/**").permitAll()
                        // Public forms: view and (where allowed) submit without authentication.
                        .requestMatchers(HttpMethod.GET, "/{schoolSlug}/api/v1/public/forms/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/{schoolSlug}/api/v1/public/forms/*/submissions").permitAll()
                        // 1. COMPLETELY PUBLIC ENDPOINTS (No Auth Required)
                        .requestMatchers(
                                "/api/v1/auth/register",
                                "/api/v1/auth/school-discovery/start",
                                "/api/v1/auth/school-discovery/verify",
                                "/api/v1/auth/school-discovery/schools",
                                "/api/v1/auth/school-discovery/select",
                                "/api/v1/public/config",
                                "/api/v1/public/schools/resolve",
                                "/api/v1/public/legal/**",
                                "/api/v1/public/website/**",
                                "/{schoolSlug}/api/v1/auth/register",
                                "/{schoolSlug}/api/v1/auth/login",
                                "/{schoolSlug}/api/v1/auth/2fa/login",
                                "/{schoolSlug}/api/v1/auth/refresh-token",
                                "/{schoolSlug}/api/v1/auth/forgot-password",
                                "/{schoolSlug}/api/v1/auth/reset-password",
                                "/{schoolSlug}/api/v1/finance/webhooks/paystack",
                                "/api/v1/public/billing/webhooks/**",
                                "/v3/api-docs/**",
                                "/swagger-ui/**",
                                "/swagger-ui.html",
                                "/error"
                        ).permitAll()

                        // Sessions and terms are reference data. Any logged-in role can read them.
                        .requestMatchers(HttpMethod.GET, "/{schoolSlug}/api/v1/academic-sessions/**").hasAuthority("ACADEMIC_SESSION_VIEW")
                        .requestMatchers(HttpMethod.GET, "/{schoolSlug}/api/v1/terms/**").hasAuthority("TERM_VIEW")

                        // 2. ACTUATOR HEALTH & METRICS SAFETY GATES
                        .requestMatchers(EndpointRequest.to("health")).permitAll()
                        // Actuator runs on an un-published management port in production.
                        .requestMatchers(EndpointRequest.to("prometheus")).permitAll()
                        .requestMatchers(EndpointRequest.to("metrics")).hasAuthority("AUDIT_LOG_VIEW")

                        // 3. STAFF / CORE SYSTEM USERS MANAGEMENT (Super Admin & Admin)
                        .requestMatchers("/{schoolSlug}/api/v1/users/**").hasAuthority("USER_VIEW")
                        .requestMatchers(HttpMethod.GET, "/{schoolSlug}/api/v1/staff/**").hasAuthority("STAFF_VIEW")
                        .requestMatchers(HttpMethod.POST, "/{schoolSlug}/api/v1/staff").hasAuthority("STAFF_CREATE")
                        .requestMatchers(HttpMethod.PUT, "/{schoolSlug}/api/v1/staff/**").hasAuthority("STAFF_UPDATE")
                        .requestMatchers(HttpMethod.POST, "/{schoolSlug}/api/v1/staff/*/deactivate").hasAuthority("STAFF_DELETE")
                        .requestMatchers(HttpMethod.POST, "/{schoolSlug}/api/v1/staff/*/roles").hasAuthority("STAFF_ASSIGN_ROLE")
                        .requestMatchers("/{schoolSlug}/api/v1/academic-sessions/**").hasAuthority("ACADEMIC_SESSION_VIEW")
                        .requestMatchers("/{schoolSlug}/api/v1/grading/results/{resultId}/override").hasAuthority("RESULT_OVERRIDE")

                        // 4. TEACHER & INSTRUCTIONAL OPERATIONS (Super Admin, Admin, and Teacher allowed)
                        .requestMatchers("/{schoolSlug}/api/v1/attendance/**").hasAuthority("ATTENDANCE_VIEW")
                        .requestMatchers("/{schoolSlug}/api/v1/grading/assessments/**").hasAuthority("ASSESSMENT_VIEW")
                        .requestMatchers(HttpMethod.POST, "/{schoolSlug}/api/v1/grading/scores").hasAuthority("SCORE_CREATE")
                        .requestMatchers(HttpMethod.DELETE, "/{schoolSlug}/api/v1/grading/scores/**").hasAuthority("SCORE_DELETE")
                        .requestMatchers(HttpMethod.POST, "/{schoolSlug}/api/v1/grading/scores/*/submit").hasAuthority("SCORE_SUBMIT")
                        .requestMatchers("/{schoolSlug}/api/v1/grading/scores/**").hasAuthority("SCORE_VIEW")

                        // 4a. ASSIGNMENTS: teacher tracking and school-wide creation are separate capabilities
                        .requestMatchers(HttpMethod.GET, "/{schoolSlug}/api/v1/assignments/*/roster").hasAuthority("ASSIGNMENT_TRACK")
                        .requestMatchers(HttpMethod.GET, "/{schoolSlug}/api/v1/assignments/*/stats").hasAuthority("ASSIGNMENT_TRACK")
                        .requestMatchers(HttpMethod.PATCH, "/{schoolSlug}/api/v1/assignments/*/tracking/*").hasAnyAuthority("ASSIGNMENT_TRACK", "ASSIGNMENT_SCORE")
                        .requestMatchers(HttpMethod.GET, "/{schoolSlug}/api/v1/assignments/reports/overview").hasAuthority("ASSIGNMENT_VIEW_REPORTS")
                        .requestMatchers(HttpMethod.POST, "/{schoolSlug}/api/v1/assignments/*/publish").hasAuthority("ASSIGNMENT_PUBLISH")
                        .requestMatchers(HttpMethod.POST, "/{schoolSlug}/api/v1/assignments/*/archive").hasAuthority("ASSIGNMENT_ARCHIVE")
                        .requestMatchers(HttpMethod.POST, "/{schoolSlug}/api/v1/assignments").hasAuthority("ASSIGNMENT_CREATE")
                        .requestMatchers(HttpMethod.PUT, "/{schoolSlug}/api/v1/assignments/*").hasAuthority("ASSIGNMENT_UPDATE")
                        .requestMatchers(HttpMethod.GET, "/{schoolSlug}/api/v1/assignments/**").hasAuthority("ASSIGNMENT_VIEW")

                        // 4b. PARENT-STUDENT RELATIONSHIP MANAGEMENT (Staff-managed connection links)
                        .requestMatchers(HttpMethod.POST, "/{schoolSlug}/api/v1/parents/map-student").hasAuthority("PARENT_CREATE")
                        .requestMatchers(HttpMethod.DELETE, "/{schoolSlug}/api/v1/parents/{parentId}/students/{studentId}").hasAuthority("PARENT_UPDATE")
                        .requestMatchers(HttpMethod.GET, "/{schoolSlug}/api/v1/parents/{parentId}/has-children").hasAuthority("PARENT_VIEW")

                        // 5. BURSARY & FINANCIAL DESK PATHS (Super Admin, Admin, and Accountant allowed)
                        .requestMatchers("/{schoolSlug}/api/v1/fee-structures/**").hasAuthority("FEE_STRUCTURE_VIEW")
                        .requestMatchers("/{schoolSlug}/api/v1/finance/transactions/{transactionId}/verify-manual").hasAuthority("PAYMENT_UPDATE")
                        .requestMatchers("/{schoolSlug}/api/v1/finance/bills/generate-mass").hasAuthority("FEE_CREATE")
                        .requestMatchers("/{schoolSlug}/api/v1/finance/bills/**").hasAuthority("FEE_VIEW")

                        // 6. PARENT PORTAL DASHBOARD ACCESSIBILITY
                        // Relationship checks happen in the service/evaluator. A JWT authority gate here
                        // would reintroduce branch filtering and break cross-branch parent access.
                        .requestMatchers("/{schoolSlug}/api/v1/parents/me/children").authenticated()
                        .requestMatchers("/{schoolSlug}/api/v1/parents/me/children/**").authenticated()
                        // Relationship checks happen in ParentAssignmentService.
                        .requestMatchers("/{schoolSlug}/api/v1/parents/me/assignments").authenticated()
                        .requestMatchers("/{schoolSlug}/api/v1/parents/me/assignments/**").authenticated()
                        // Future Hostel & Transport parent routes stay cross-branch; services enforce linked-child access.
                        .requestMatchers("/{schoolSlug}/api/v1/parents/me/hostel", "/{schoolSlug}/api/v1/parents/me/hostel/**").authenticated()
                        .requestMatchers("/{schoolSlug}/api/v1/parents/me/transport", "/{schoolSlug}/api/v1/parents/me/transport/**").authenticated()

                        // 7. GLOBAL READ-ONLY OR MIXED CAPABILITIES (FIXED PATHS WITHOUT /api/v1 PREFIX)
                        // A parent opens their own child's profile and history without STUDENT_VIEW. These two only let the request
                        // reach the controller, whose @PreAuthorize is the real rule: STUDENT_VIEW, or a parent link to that exact student.
                        .requestMatchers(HttpMethod.GET, "/{schoolSlug}/api/v1/students/{studentId}").authenticated()
                        .requestMatchers(HttpMethod.GET, "/{schoolSlug}/api/v1/students/{studentId}/enrollment-history").authenticated()
                        .requestMatchers(HttpMethod.GET, "/{schoolSlug}/api/v1/students/**").hasAuthority("STUDENT_VIEW")
                        .requestMatchers(HttpMethod.POST, "/{schoolSlug}/api/v1/students/**").hasAuthority("STUDENT_CREATE")
                        .requestMatchers(HttpMethod.PUT, "/{schoolSlug}/api/v1/students/**").hasAuthority("STUDENT_UPDATE")

                        // Reactivating archived records is an update, not a create, so each one asks for its own update permission
                        .requestMatchers(HttpMethod.POST, "/{schoolSlug}/api/v1/academics/classes/*/reactivate").hasAuthority("CLASS_UPDATE")
                        .requestMatchers(HttpMethod.POST, "/{schoolSlug}/api/v1/academics/class-sections/*/reactivate").hasAuthority("CLASS_SECTION_UPDATE")
                        .requestMatchers(HttpMethod.POST, "/{schoolSlug}/api/v1/academics/subjects/*/reactivate").hasAuthority("SUBJECT_UPDATE")

                        // Classroom Structure Matchers matching your exact OpenAPI routes
                        .requestMatchers(HttpMethod.GET, "/{schoolSlug}/api/v1/academics/**").hasAuthority("CLASS_VIEW")
                        .requestMatchers(HttpMethod.POST, "/{schoolSlug}/api/v1/academics/**").hasAuthority("CLASS_CREATE")
                        .requestMatchers(HttpMethod.PUT, "/{schoolSlug}/api/v1/academics/**").hasAuthority("CLASS_UPDATE")
                        .requestMatchers(HttpMethod.PATCH, "/{schoolSlug}/api/v1/academics/**").hasAuthority("CLASS_UPDATE")

                        .requestMatchers(HttpMethod.POST, "/{schoolSlug}/api/v1/notifications/manage").hasAuthority("NOTIFICATION_SEND")
                        .requestMatchers(HttpMethod.GET, "/{schoolSlug}/api/v1/notifications/manage").hasAuthority("NOTIFICATION_MANAGE")
                        .requestMatchers("/{schoolSlug}/api/v1/notifications/**").hasAuthority("NOTIFICATION_VIEW")
                        .requestMatchers(HttpMethod.GET, "/{schoolSlug}/api/v1/communication/announcements/**").hasAuthority("ANNOUNCEMENT_VIEW")
                        .requestMatchers(HttpMethod.POST, "/{schoolSlug}/api/v1/communication/announcements").hasAuthority("ANNOUNCEMENT_CREATE")
                        .requestMatchers(HttpMethod.PUT, "/{schoolSlug}/api/v1/communication/announcements/**").hasAuthority("ANNOUNCEMENT_UPDATE")
                        .requestMatchers(HttpMethod.POST, "/{schoolSlug}/api/v1/communication/announcements/*/publish").hasAuthority("ANNOUNCEMENT_PUBLISH")
                        .requestMatchers(HttpMethod.POST, "/{schoolSlug}/api/v1/communication/announcements/*/archive").hasAuthority("ANNOUNCEMENT_DELETE")
                        .requestMatchers(HttpMethod.GET, "/{schoolSlug}/api/v1/communication/messages").hasAuthority("MESSAGE_VIEW")
                        .requestMatchers(HttpMethod.POST, "/{schoolSlug}/api/v1/communication/messages").hasAuthority("MESSAGE_SEND")
                        .requestMatchers(HttpMethod.GET, "/{schoolSlug}/api/v1/reports/jobs/*/export").hasAuthority("REPORT_EXPORT")
                        .requestMatchers(HttpMethod.GET, "/{schoolSlug}/api/v1/reports/jobs/*/print").hasAuthority("REPORT_PRINT")
                        .requestMatchers(HttpMethod.GET, "/{schoolSlug}/api/v1/reports/jobs/**").hasAuthority("REPORT_VIEW")
                        .requestMatchers(HttpMethod.POST, "/{schoolSlug}/api/v1/reports/jobs").hasAuthority("REPORT_GENERATE")
                        .requestMatchers(HttpMethod.GET, "/{schoolSlug}/api/v1/library/books/**").hasAuthority("BOOK_VIEW")
                        .requestMatchers(HttpMethod.POST, "/{schoolSlug}/api/v1/library/books").hasAuthority("BOOK_CREATE")
                        .requestMatchers(HttpMethod.PUT, "/{schoolSlug}/api/v1/library/books/**").hasAuthority("BOOK_UPDATE")
                        .requestMatchers(HttpMethod.DELETE, "/{schoolSlug}/api/v1/library/books/**").hasAuthority("BOOK_DELETE")
                        .requestMatchers(HttpMethod.POST, "/{schoolSlug}/api/v1/library/books/*/archive").hasAuthority("BOOK_DELETE")
                        .requestMatchers(HttpMethod.POST, "/{schoolSlug}/api/v1/library/books/*/issue").hasAuthority("BOOK_ISSUE")
                        .requestMatchers(HttpMethod.POST, "/{schoolSlug}/api/v1/library/loans/*/return").hasAuthority("BOOK_RETURN")
                        .requestMatchers(HttpMethod.GET, "/{schoolSlug}/api/v1/library/loans").hasAuthority("BOOK_VIEW")
                        .requestMatchers(HttpMethod.GET, "/{schoolSlug}/api/v1/library/reports").hasAuthority("LIBRARY_REPORT_VIEW")
                        .requestMatchers(HttpMethod.GET, "/{schoolSlug}/api/v1/audit/logs").hasAuthority("AUDIT_LOG_VIEW")
                        .requestMatchers(HttpMethod.POST, "/{schoolSlug}/api/v1/finance/payments").hasAuthority("PAYMENT_RECORD")
                        .requestMatchers(HttpMethod.POST, "/{schoolSlug}/api/v1/finance/payments/*/reverse").hasAuthority("PAYMENT_REVERSE")
                        .requestMatchers(HttpMethod.POST, "/{schoolSlug}/api/v1/finance/payments/*/refund").hasAuthority("PAYMENT_REFUND")
                        .requestMatchers(HttpMethod.GET, "/{schoolSlug}/api/v1/finance/reports").hasAuthority("FINANCIAL_REPORT_VIEW")
                        .requestMatchers("/{schoolSlug}/api/v1/calendar-events/**").hasAuthority("CALENDAR_VIEW")

                        // Careers recruitment (school-side, tenant/branch protected)
                        .requestMatchers(HttpMethod.GET, "/{schoolSlug}/api/v1/careers/recruitment/vacancies/**").hasAuthority("CAREER_VACANCY_VIEW")
                        .requestMatchers(HttpMethod.POST, "/{schoolSlug}/api/v1/careers/recruitment/vacancies").hasAuthority("CAREER_VACANCY_MANAGE")
                        .requestMatchers(HttpMethod.PUT, "/{schoolSlug}/api/v1/careers/recruitment/vacancies/**").hasAuthority("CAREER_VACANCY_MANAGE")
                        .requestMatchers(HttpMethod.POST, "/{schoolSlug}/api/v1/careers/recruitment/vacancies/*/publish").hasAuthority("CAREER_VACANCY_MANAGE")
                        .requestMatchers(HttpMethod.POST, "/{schoolSlug}/api/v1/careers/recruitment/vacancies/*/close").hasAuthority("CAREER_VACANCY_MANAGE")
                        .requestMatchers(HttpMethod.POST, "/{schoolSlug}/api/v1/careers/recruitment/vacancies/*/archive").hasAuthority("CAREER_VACANCY_MANAGE")
                        .requestMatchers(HttpMethod.GET, "/{schoolSlug}/api/v1/careers/recruitment/applications/*/interviews").hasAnyAuthority("CAREER_INTERVIEW_VIEW","CAREER_INTERVIEW_ASSIGNED_VIEW","CAREER_INTERVIEW_MANAGE")
                        .requestMatchers(HttpMethod.POST, "/{schoolSlug}/api/v1/careers/recruitment/applications/*/interviews").hasAuthority("CAREER_INTERVIEW_MANAGE")
                        .requestMatchers(HttpMethod.GET, "/{schoolSlug}/api/v1/careers/recruitment/interviews/**").hasAnyAuthority("CAREER_INTERVIEW_VIEW","CAREER_INTERVIEW_ASSIGNED_VIEW","CAREER_INTERVIEW_MANAGE")
                        .requestMatchers(HttpMethod.POST, "/{schoolSlug}/api/v1/careers/recruitment/interviews/*/send-invitation").hasAuthority("CAREER_INTERVIEW_MANAGE")
                        .requestMatchers(HttpMethod.POST, "/{schoolSlug}/api/v1/careers/recruitment/interviews/*/reschedule").hasAuthority("CAREER_INTERVIEW_MANAGE")
                        .requestMatchers(HttpMethod.POST, "/{schoolSlug}/api/v1/careers/recruitment/interviews/*/cancel").hasAuthority("CAREER_INTERVIEW_MANAGE")
                        .requestMatchers(HttpMethod.POST, "/{schoolSlug}/api/v1/careers/recruitment/interviews/*/complete").hasAuthority("CAREER_INTERVIEW_MANAGE")
                        .requestMatchers(HttpMethod.GET, "/{schoolSlug}/api/v1/careers/recruitment/applications/**").hasAuthority("CAREER_APPLICATION_VIEW")
                        .requestMatchers(HttpMethod.POST, "/{schoolSlug}/api/v1/careers/recruitment/applications/*/status").hasAuthority("CAREER_APPLICATION_MANAGE")
                        .requestMatchers(HttpMethod.POST, "/{schoolSlug}/api/v1/careers/recruitment/applications/*/notes").hasAuthority("CAREER_APPLICATION_MANAGE")
                        .requestMatchers(HttpMethod.POST, "/{schoolSlug}/api/v1/careers/recruitment/applications/*/reviews").hasAuthority("CAREER_APPLICATION_MANAGE")

                        // Catch-all safety net for any other requests (e.g. initialization checkouts, receipts, etc.)
                        .anyRequest().authenticated()
                )
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(restAuthenticationEntryPoint)   // 401
                        .accessDeniedHandler(restAccessDeniedHandler)             // 403
                )
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
