package ai.timefold.solver.core.impl.heuristic.selector.common;

import java.util.Comparator;
import java.util.List;

import ai.timefold.solver.core.impl.heuristic.selector.common.decorator.SelectionSorter;
import ai.timefold.solver.core.testutil.CodeAssertable;

public class CodeAssertableSorter<T extends CodeAssertable> implements SelectionSorter<Object, T> {

    @Override
    public void sort(Object solution, List<T> selectionList) {
        selectionList.sort(Comparator.comparing(CodeAssertable::getCode));
    }

}
