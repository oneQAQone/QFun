/*****************************************************************************
 * Licensed to the Apache Software Foundation (ASF) under one                *
 * or more contributor license agreements.  See the NOTICE file              *
 * distributed with this work for additional information                     *
 * regarding copyright ownership.  The ASF licenses this file                *
 * to you under the Apache License, Version 2.0 (the                         *
 * "License"); you may not use this file except in compliance                *
 * with the License.  You may obtain a copy of the License at                *
 *                                                                           *
 *     http://www.apache.org/licenses/LICENSE-2.0                            *
 *                                                                           *
 * Unless required by applicable law or agreed to in writing,                *
 * software distributed under the License is distributed on an               *
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY                    *
 * KIND, either express or implied.  See the License for the                 *
 * specific language governing permissions and limitations                   *
 * under the License.                                                        *
 *                                                                           *
 *                                                                           *
 * This file is part of the BeanShell Java Scripting distribution.           *
 * Documentation and updates may be found at http://www.beanshell.org/       *
 * Patrick Niemeyer (pat@pat.net)                                            *
 * Author of Learning Java, O'Reilly & Associates                            *
 *                                                                           *
 *****************************************************************************/


package bsh;

class BSHUnaryExpression extends SimpleNode implements ParserConstants {
    public int kind;
    public boolean postfix = false;

    BSHUnaryExpression(int id) {
        super(id);
    }

    public Object eval(CallStack callstack, Interpreter interpreter)
            throws EvalError {
        Node node = jjtGetChild(0);

        // If this is a unary increment of decrement (either pre or postfix)
        // then we need an LHS to which to assign the result.  Otherwise
        // just do the unary operation for the value.
        try {
            if (kind == INCR || kind == DECR) {
                LHS lhs = ((BSHPrimaryExpression) node).toLHS(
                        callstack, interpreter);
                return lhsUnaryOperation(lhs, interpreter.getStrictJava());
            } else
                return
                        unaryOperation(node.eval(callstack, interpreter), kind);
        } catch (UtilEvalError e) {
            throw e.toEvalError(this, callstack);
        }
    }

    private Object lhsUnaryOperation(LHS lhs, boolean strictJava)
            throws UtilEvalError {
        Interpreter.debug("lhsUnaryOperation");
        Object prevalue = lhs.getValue();
        Object postvalue = unaryOperation(prevalue, kind);
        // The value of ++x has the type of the variable, including boxing.
        if (!(prevalue instanceof Primitive))
            postvalue = Primitive.unwrap(postvalue);
        lhs.assign(postvalue, strictJava);
        return postfix ? prevalue : postvalue;
    }

    private Object unaryOperation(Object op, int kind) throws UtilEvalError {
        if (op != null && Primitive.isWrapperType(op.getClass()))
            op = Primitive.wrap(op, Primitive.unboxType(op.getClass()));

        if (!(op instanceof Primitive))
            throw new UtilEvalError("Unary operation " + tokenImage[kind]
                    + " inappropriate for object");

        return Operators.unaryOperation((Primitive) op, kind);
    }

    @Override
    public String toString() {
        return super.toString() + ": " + tokenImage[kind];
    }
}
