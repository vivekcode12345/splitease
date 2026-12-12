package com.splitease.expense;

import com.splitease.common.exception.ApiException;
import com.splitease.group.ExpenseGroup;
import com.splitease.group.ExpenseGroupRepository;
import com.splitease.group.GroupMemberRepository;
import com.splitease.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExpenseCsvExportServiceTest {

    @Mock private ExpenseRepository expenseRepository;
    @Mock private ExpenseSplitRepository splitRepository;
    @Mock private ExpenseGroupRepository groupRepository;
    @Mock private GroupMemberRepository memberRepository;
    @Mock private UserRepository userRepository;
    @Mock private ExpenseService expenseService;

    @InjectMocks
    private ExpenseCsvExportService exportService;

    @Test
    void escapesCsvSyntaxAndProtectsFormulaCells() {
        assertThat(ExpenseCsvExportService.escapeCell("=1+1")).isEqualTo("'=1+1");
        assertThat(ExpenseCsvExportService.escapeCell("+SUM(A1:A2)")).isEqualTo("'+SUM(A1:A2)");
        assertThat(ExpenseCsvExportService.escapeCell("-2")).isEqualTo("'-2");
        assertThat(ExpenseCsvExportService.escapeCell("@value")).isEqualTo("'@value");
        assertThat(ExpenseCsvExportService.escapeCell("\t=1+1")).isEqualTo("'\t=1+1");
        assertThat(ExpenseCsvExportService.escapeCell("\r=1+1")).isEqualTo("\"'\r=1+1\"");
        assertThat(ExpenseCsvExportService.escapeCell("a,\"b\"\r\nc"))
                .isEqualTo("\"a,\"\"b\"\"\r\nc\"");
    }

    @Test
    void normalizesUnicodeGroupNameForDownloadFilename() {
        assertThat(ExpenseCsvExportService.slug("Café Crew")).isEqualTo("cafe-crew");
        assertThat(ExpenseCsvExportService.slug("東京")).isEqualTo("group");
    }

    @Test
    void rejectsExportsOverTheRowLimitBeforeStartingTheStream() {
        when(memberRepository.existsByGroupIdAndUserId(4L, 7L)).thenReturn(true);
        when(groupRepository.findById(4L))
                .thenReturn(Optional.of(ExpenseGroup.builder().id(4L).name("Group").build()));
        when(expenseRepository.searchIds(eq(4L), any(ExpenseFilters.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(1L), PageRequest.of(0, 1), 10_001));

        assertThatThrownBy(() -> exportService.prepare(
                4L, 7L, ExpenseFilters.parse(null, null, null, null, null, null, null)))
                .isInstanceOf(ApiException.class)
                .hasMessage("CSV export is limited to 10,000 expenses")
                .extracting("code")
                .isEqualTo("EXPORT_TOO_LARGE");
    }
}
