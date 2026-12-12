package com.splitease.expense;

import com.splitease.common.exception.ApiException;
import com.splitease.group.ExpenseGroup;
import com.splitease.group.ExpenseGroupRepository;
import com.splitease.group.GroupMemberRepository;
import com.splitease.expense.dto.ExpenseResponse;
import com.splitease.user.User;
import com.splitease.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ExpenseCsvExportService {

    static final int MAX_ROWS = 10_000;
    private static final int CHUNK_SIZE = 500;
    private static final Pattern SLUG_SEPARATOR = Pattern.compile("[^a-z0-9]+");

    private final ExpenseRepository expenseRepository;
    private final ExpenseSplitRepository splitRepository;
    private final ExpenseGroupRepository groupRepository;
    private final GroupMemberRepository memberRepository;
    private final UserRepository userRepository;
    private final ExpenseService expenseService;

    public ExpenseCsvExport prepare(Long groupId, Long currentUserId, ExpenseFilters filters) {
        if (!memberRepository.existsByGroupIdAndUserId(groupId, currentUserId)) {
            throw ApiException.forbidden("NOT_MEMBER", "You are not a member of this group");
        }
        ExpenseGroup group = groupRepository.findById(groupId)
                .orElseThrow(() -> ApiException.notFound("GROUP_NOT_FOUND", "Group not found"));
        var countPage = expenseRepository.searchIds(groupId, filters, PageRequest.of(
                0, 1, Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"))));
        if (countPage.getTotalElements() > MAX_ROWS) {
            throw ApiException.unprocessableEntity("EXPORT_TOO_LARGE",
                    "CSV export is limited to 10,000 expenses");
        }

        List<Long> memberIds = new ArrayList<>();
        memberRepository.findByGroupId(groupId).stream().map(member -> member.getUserId()).forEach(memberIds::add);
        memberIds.addAll(splitRepository.findSplitUserIdsByGroupId(groupId));
        memberIds.addAll(expenseRepository.findPayerIdsByGroupId(groupId));
        List<Long> uniqueIds = memberIds.stream().distinct().sorted().toList();
        Map<Long, String> memberNames = new LinkedHashMap<>();
        userRepository.findAllById(uniqueIds).stream()
                .sorted(Comparator.comparing(User::getId))
                .forEach(user -> memberNames.put(user.getId(), user.getName()));
        List<Column> columns = memberNames.entrySet().stream()
                .map(entry -> new Column(entry.getKey(), entry.getValue()))
                .toList();

        String filename = slug(group.getName()) + "-expenses.csv";
        return new ExpenseCsvExport(filename,
                output -> writeExport(output, groupId, currentUserId, filters, columns, countPage.getTotalElements()));
    }

    private void writeExport(
            OutputStream output,
            Long groupId,
            Long currentUserId,
            ExpenseFilters filters,
            List<Column> columns,
            long totalRows) throws IOException {
        BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(output, StandardCharsets.UTF_8));
        List<String> headers = new ArrayList<>(List.of("date", "description", "category", "paid by", "total", "split type"));
        columns.stream().map(Column::name).forEach(headers::add);
        writeRow(writer, headers);

        for (int page = 0; (long) page * CHUNK_SIZE < totalRows; page++) {
            List<ExpenseResponse> expenses = expenseService.getExportPage(
                    groupId, currentUserId, filters, page, CHUNK_SIZE);
            for (ExpenseResponse expense : expenses) {
                Map<Long, String> owedByUser = new LinkedHashMap<>();
                expense.getSplits().forEach(split -> owedByUser.put(
                        split.getUserId(), split.getOwedAmount().toPlainString()));
                List<String> cells = new ArrayList<>(List.of(
                        expense.getCreatedAt().toString(),
                        expense.getDescription(),
                        expense.getCategory(),
                        expense.getPaidByName(),
                        expense.getTotalAmount().toPlainString(),
                        expense.getSplitType().name()));
                columns.forEach(column -> cells.add(owedByUser.getOrDefault(column.userId(), "0.00")));
                writeRow(writer, cells);
            }
        }
        writer.flush();
    }

    private void writeRow(BufferedWriter writer, List<String> cells) throws IOException {
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0) writer.write(',');
            writer.write(escapeCell(cells.get(i)));
        }
        writer.write("\r\n");
    }

    static String escapeCell(String value) {
        String safe = value == null ? "" : value;
        if (!safe.isEmpty() && "=+-@\t\r".indexOf(safe.charAt(0)) >= 0) {
            safe = "'" + safe;
        }
        if (safe.indexOf(',') >= 0 || safe.indexOf('"') >= 0
                || safe.indexOf('\n') >= 0 || safe.indexOf('\r') >= 0) {
            return "\"" + safe.replace("\"", "\"\"") + "\"";
        }
        return safe;
    }

    static String slug(String groupName) {
        String normalized = Normalizer.normalize(groupName, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT);
        String slug = SLUG_SEPARATOR.matcher(normalized).replaceAll("-").replaceAll("^-|-$", "");
        return slug.isBlank() ? "group" : slug;
    }

    private record Column(Long userId, String name) {
    }
}
