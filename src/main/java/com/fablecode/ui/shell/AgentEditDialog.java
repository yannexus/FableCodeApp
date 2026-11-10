package com.fablecode.ui.shell;

import com.fablecode.agent.AcpConfigRepository;
import com.fablecode.agent.AgentCommandResolver;
import com.fablecode.agent.AgentProfile;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.components.FButton;
import com.fablecode.ui.components.FField;
import com.fablecode.ui.dialog.FxDialog;
import com.fablecode.ui.components.FSwitch;
import com.fablecode.ui.components.FTextArea;
import com.fablecode.ui.components.FTextField;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * 新增 / 编辑 Agent 的弹窗（UI_DESIGN §9.2）。
 *
 * <p>
 * 只做界面与行内校验，不写盘：保存回调把结果交给设置页，由设置页攒进草稿、走统一的 Save 链路。
 * 校验规则与 {@link AcpConfigRepository#save} 共用同一套（{@code isValidId} / {@code argMaxLength}），
 * 避免「界面放过、落盘炸」。
 * </p>
 *
 * <p>
 * 原型里的 Transport 分段（Local CLI / HTTP service）与 Protocol 下拉没有搬过来：
 * {@link AgentProfile} 目前只有 {@code command / args / env}，没有 transport 与 baseUrl 字段，
 * 搬过来会变成点了也没作用的假控件。差异登记见 {@code docs/HANDOFF.md} 的偏差表。
 * </p>
 */
final class AgentEditDialog {

  private AgentEditDialog() {
  }

  /**
   * 弹出弹窗。
   *
   * @param host    弹窗宿主（设置页所在的 StackPane）
   * @param existing 被编辑的 Agent；{@code null} 表示新增
   * @param others  其它 Agent（用于 ID 查重，调用方负责排除自身）
   * @param onSave  校验通过后的回调（在 JavaFX 线程上同步调用）
   */
  static void show(StackPane host, AgentProfile existing, List<AgentProfile> others,
      Consumer<AgentProfile> onSave) {
    boolean adding = existing == null;
    String originalId = adding ? "" : existing.id();
    List<AgentProfile> siblings = others == null ? List.of() : others;

    FTextField idField = new FTextField(originalId).mono();
    idField.setMaxWidth(Double.MAX_VALUE);
    FField id = FField.of(I18n.get(I18nKeys.UI_AGENT_EDIT_ID), idField)
        .required(true)
        .hint(I18n.get(I18nKeys.UI_AGENT_EDIT_ID_HINT));

    FTextField nameField = new FTextField(adding ? "" : existing.displayName());
    nameField.setMaxWidth(Double.MAX_VALUE);
    FField name = FField.of(I18n.get(I18nKeys.UI_AGENT_EDIT_NAME), nameField);

    FTextField commandField = new FTextField(adding ? "" : nullToEmpty(existing.command())).mono();
    commandField.setMaxWidth(Double.MAX_VALUE);
    HBox.setHgrow(commandField, Priority.ALWAYS);
    FButton check = FButton.of(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_CHECK))
        .size(FButton.Size.MINI);
    HBox commandRow = new HBox(8, commandField, check);
    commandRow.setAlignment(Pos.CENTER_LEFT);
    FField command = FField.of(I18n.get(I18nKeys.UI_AGENT_EDIT_COMMAND), commandRow)
        .required(true)
        .hint(I18n.get(I18nKeys.UI_AGENT_EDIT_COMMAND_HINT));
    check.setOnAction(event -> {
      String value = commandField.getText() == null ? "" : commandField.getText().trim();
      Optional<Path> hit = AgentCommandResolver.resolve(value);
      if (hit.isPresent()) {
        command.success(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_CHECK_OK, hit.get().toString()));
      } else {
        command.error(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_CHECK_MISSING, value));
      }
    });

    FTextArea argsField = new FTextArea(adding ? "" : String.join("\n", existing.args()))
        .mono()
        .autoGrow(56, 100);
    FField args = FField.of(I18n.get(I18nKeys.UI_AGENT_EDIT_ARGS), argsField)
        .hint(I18n.get(I18nKeys.UI_AGENT_EDIT_ARGS_HINT));

    VBox envRows = new VBox(6);
    FField env = FField.of(I18n.get(I18nKeys.UI_AGENT_EDIT_ENV), envRows)
        .hint(I18n.get(I18nKeys.UI_AGENT_EDIT_ENV_HINT));
    if (!adding) {
      existing.env().forEach((key, value) -> envRows.getChildren().add(envRow(envRows, key, value)));
    }
    FButton addEnv = FButton.of(I18n.get(I18nKeys.UI_AGENT_EDIT_ENV_ADD)).size(FButton.Size.MINI);
    // 新增行插在按钮之前，按钮永远在最后一行——否则加第二条时视觉顺序会乱
    addEnv.setOnAction(event -> envRows.getChildren().add(
        envRows.getChildren().indexOf(addEnv), envRow(envRows, "", "")));
    envRows.getChildren().add(addEnv);

    FSwitch enabledSwitch = new FSwitch();
    enabledSwitch.setSelected(adding || existing.isEnabled());
    Label enabledLabel = new Label(I18n.get(I18nKeys.UI_AGENT_EDIT_ENABLED));
    // 用字段标签的样式类，否则普通 Label 会拿到次要文字色，看着像禁用
    enabledLabel.getStyleClass().add("f-field-label");
    HBox enabledRow = new HBox(8, enabledSwitch, enabledLabel);
    enabledRow.setAlignment(Pos.CENTER_LEFT);
    FField enabled = FField.of("", enabledRow);
    enabled.labelNode().setVisible(false);
    enabled.labelNode().setManaged(false);

    // ID 与显示名并排：原型 .form-grid 就是两列，同时给下面的字段省高度
    // （窗口高度上限是屏幕的 86%，短表单没必要一字段一行）。
    // 用 GridPane 的 50% 列约束而不是 HBox + HGrow：后者要靠 prefWidth 拉平，
    // 而 FField 里可换行的提示文字在窄 pref 下会算出一堆行高，把整行撑爆。
    GridPane idNameRow = new GridPane();
    idNameRow.setHgap(10);
    ColumnConstraints half = new ColumnConstraints();
    half.setPercentWidth(50);
    half.setHgrow(Priority.ALWAYS);
    ColumnConstraints half2 = new ColumnConstraints();
    half2.setPercentWidth(50);
    half2.setHgrow(Priority.ALWAYS);
    idNameRow.getColumnConstraints().addAll(half, half2);
    for (FField field : List.of(id, name)) {
      field.setMaxWidth(Double.MAX_VALUE);
    }
    idNameRow.add(id, 0, 0);
    idNameRow.add(name, 1, 0);

    VBox content = new VBox(10, idNameRow, command, args, env, enabled);
    content.setFillWidth(true);

    // 真实的模态子窗口（owned Stage）：标题栏是窗口自己的，能拖出主窗口，不受场景裁剪
    FxDialog dialog = FxDialog.of(
        I18n.get(adding ? I18nKeys.UI_AGENT_EDIT_TITLE_ADD : I18nKeys.UI_AGENT_EDIT_TITLE),
        I18n.get(I18nKeys.UI_AGENT_EDIT_SUBTITLE))
        .size(FxDialog.Size.MEDIUM);
    dialog.setContent(content);

    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_SETTINGS_CANCEL));
    cancel.setOnAction(event -> dialog.hide());
    FButton save = FButton.of(I18n.get(I18nKeys.UI_AGENT_EDIT_SAVE), FButton.Variant.PRIMARY);
    save.setOnAction(event -> {
      id.clearMessage();
      idField.error(false);
      command.clearMessage();
      commandField.error(false);

      String nextId = trim(idField.getText());
      String nextCommand = trim(commandField.getText());
      String idError = checkId(nextId, siblings, originalId);
      String commandError = nextCommand.isEmpty() ? I18nKeys.UI_AGENT_EDIT_ERROR_COMMAND_REQUIRED : "";
      if (!idError.isEmpty()) {
        id.error(I18n.get(idError));
        idField.error(true);
      }
      if (!commandError.isEmpty()) {
        command.error(I18n.get(commandError));
        commandField.error(true);
      }
      if (!idError.isEmpty() || !commandError.isEmpty()) {
        // 弹窗保持打开、输入保留（UI_DESIGN §9.2）
        return;
      }
      AgentProfile profile = new AgentProfile(nextId, trim(nameField.getText()), nextCommand,
          parseArgs(argsField.getText()), enabledSwitch.isSelected(), parseEnv(envRows));
      dialog.hide();
      onSave.accept(profile);
    });
    dialog.addAction(cancel);
    dialog.addAction(save);
    dialog.show(host);
  }

  /**
   * ID 校验：必填 → 形态 → 查重（编辑时排除自身）。
   *
   * @return 错误文案的 i18n key；合法时返回空串
   */
  static String checkId(String id, List<AgentProfile> siblings, String editingId) {
    if (id == null || id.isBlank()) {
      return I18nKeys.UI_AGENT_EDIT_ERROR_ID_REQUIRED;
    }
    if (!AcpConfigRepository.isValidId(id)) {
      return I18nKeys.UI_AGENT_EDIT_ERROR_ID_INVALID;
    }
    for (AgentProfile sibling : siblings) {
      if (sibling.id().equals(id) && !sibling.id().equals(editingId)) {
        return I18nKeys.UI_AGENT_EDIT_ERROR_ID_DUPLICATE;
      }
    }
    return "";
  }

  /**
   * 参数按行拆分：去空行、去首尾空白，不按空格再拆（路径里可能带空格）。
   *
   * @param text 文本域内容
   * @return 参数列表
   */
  static List<String> parseArgs(String text) {
    if (text == null || text.isBlank()) {
      return List.of();
    }
    List<String> result = new ArrayList<>();
    for (String line : text.split("\\R")) {
      String value = line.trim();
      if (!value.isEmpty()) {
        result.add(value);
      }
    }
    return List.copyOf(result);
  }

  /**
   * 环境变量行 → map（键为空的行忽略，重复键后者覆盖前者）。
   */
  private static Map<String, String> parseEnv(VBox rows) {
    Map<String, String> env = new LinkedHashMap<>();
    for (var node : rows.getChildren()) {
      if (!(node instanceof HBox row)) {
        continue;
      }
      FTextField key = (FTextField) row.getChildren().get(0);
      FTextField value = (FTextField) row.getChildren().get(1);
      String name = trim(key.getText());
      if (!name.isEmpty()) {
        env.put(name, trim(value.getText()));
      }
    }
    return env;
  }

  /**
   * 一行环境变量：KEY / Value / Remove。
   */
  private static HBox envRow(VBox rows, String key, String value) {
    FTextField keyField = new FTextField(key).mono();
    keyField.setPromptText(I18n.get(I18nKeys.UI_AGENT_EDIT_ENV_KEY));
    keyField.setPrefWidth(160);
    FTextField valueField = new FTextField(value).mono();
    valueField.setPromptText(I18n.get(I18nKeys.UI_AGENT_EDIT_ENV_VALUE));
    HBox.setHgrow(valueField, Priority.ALWAYS);
    valueField.setMaxWidth(Double.MAX_VALUE);
    FButton remove = FButton.of(I18n.get(I18nKeys.UI_AGENT_EDIT_ENV_REMOVE))
        .size(FButton.Size.MINI);
    HBox row = new HBox(8, keyField, valueField, remove);
    row.setAlignment(Pos.CENTER_LEFT);
    // 「Add variable」按钮不在这行里，删行不会把它一起带走（删完只剩它也是合法状态）
    remove.setOnAction(event -> rows.getChildren().remove(row));
    return row;
  }

  /**
   * 去首尾空白，{@code null} 当空串。
   */
  private static String trim(String value) {
    return value == null ? "" : value.trim();
  }

  /**
   * {@code null} 当空串。
   */
  private static String nullToEmpty(String value) {
    return value == null ? "" : value;
  }
}
