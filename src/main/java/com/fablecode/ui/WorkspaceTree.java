package com.fablecode.ui;

import com.fable.components.FTree;
import com.fable.config.WindowConstants;

import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;
import javax.swing.event.TreeExpansionEvent;
import javax.swing.event.TreeWillExpandListener;
import javax.swing.tree.ExpandVetoException;
import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * 惰性加载的工作区文件树。
 *
 * <p>目录只在用户展开时读取子项，避免一次性扫描深目录或超大目录。节点值仍是
 * {@link File}，因此继续复用 FableUI 的文件系统图标与整行悬停样式。</p>
 */
public final class WorkspaceTree extends FTree {

    /**
     * 创建空树。
     */
    public WorkspaceTree() {
        super();
        setRootVisible(true);
        setShowsRootHandles(true);
        addTreeWillExpandListener(new TreeWillExpandListener() {
            @Override
            public void treeWillExpand(TreeExpansionEvent event) throws ExpandVetoException {
                Object component = event.getPath().getLastPathComponent();
                if (component instanceof FileNode node) {
                    loadChildren(node);
                }
            }

            @Override
            public void treeWillCollapse(TreeExpansionEvent event) throws ExpandVetoException {
                // 折叠不释放已加载的子节点，避免反复扫描目录。
            }
        });
    }

    /**
     * 设置工作区根目录。
     *
     * @param directory 目录
     */
    public void setRoot(Path directory) {
        File root = directory.toFile();
        FileNode rootNode = new FileNode(root);
        DefaultTreeModel model = new DefaultTreeModel(rootNode, true);
        setModel(model);
        loadChildren(rootNode);
        expandPath(new TreePath(rootNode.getPath()));
        setSelectionRow(0);
    }

    /**
     * 加载目录节点的直接子项。
     *
     * @param node 目录节点
     */
    private void loadChildren(FileNode node) {
        if (node.loaded() || !node.file().isDirectory()) {
            return;
        }
        node.markLoaded();
        File[] children = node.file().listFiles();
        if (children == null) {
            return;
        }
        List<File> sorted = new ArrayList<>();
        for (File child : children) {
            if (!child.isHidden() && !child.getName().startsWith(".")) {
                sorted.add(child);
            }
        }
        sorted.sort(FILE_ORDER);
        int limit = Math.min(sorted.size(), WindowConstants.FILE_TREE_MAX_CHILDREN);
        for (int index = 0; index < limit; index++) {
            node.add(new FileNode(sorted.get(index)));
        }
        if (getModel() instanceof DefaultTreeModel model) {
            model.nodeStructureChanged(node);
        }
    }

    /**
     * 文件系统节点。
     *
     * <p>目录节点即使尚未加载子项也允许有子节点，因此空目录与未展开目录都会显示
     * 展开箭头；首次展开时再读取磁盘。</p>
     */
    private static final class FileNode extends DefaultMutableTreeNode {

        /** 对应文件。 */
        private final File file;

        /** 是否已读取过子项。 */
        private boolean loaded;

        /**
         * 创建节点。
         *
         * @param file 文件
         */
        private FileNode(File file) {
            super(file, file.isDirectory());
            this.file = file;
        }

        /**
         * 对应文件。
         *
         * @return 文件
         */
        private File file() {
            return file;
        }

        /**
         * 是否已加载。
         *
         * @return 已加载为 {@code true}
         */
        private boolean loaded() {
            return loaded;
        }

        /**
         * 标记已加载。
         */
        private void markLoaded() {
            loaded = true;
        }
    }
}
