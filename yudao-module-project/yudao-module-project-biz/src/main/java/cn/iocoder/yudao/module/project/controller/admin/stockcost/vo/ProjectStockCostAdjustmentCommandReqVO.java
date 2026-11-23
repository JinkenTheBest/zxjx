package cn.iocoder.yudao.module.project.controller.admin.stockcost.vo;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.service.stockcost.ProjectStockCostAdjustmentCommandDTO;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import java.io.IOException;
import lombok.Data;
import java.math.BigDecimal;
import java.util.*;

/** HTTP字符串合同；只转换已确认输入，不接受业务状态或任意流程变量。 */
public final class ProjectStockCostAdjustmentCommandReqVO {
    private ProjectStockCostAdjustmentCommandReqVO() {}
    public static class Strict {
        @JsonAnySetter public void unexpected(String key,JsonNode value){throw bad("不允许提交字段："+key);}
    }
    @Data public static class Save extends Strict {
        @JsonDeserialize(using=TextOnly.class)
        private String id,requestKey,sourceDocumentId,sourceItemId,warehouseId,targetUnitPrice,reason,taxRate;
        public ProjectStockCostAdjustmentCommandDTO.SaveDraft command(boolean update){
            ProjectStockCostAdjustmentCommandDTO.SaveDraft c=new ProjectStockCostAdjustmentCommandDTO.SaveDraft();
            if(update)c.setId(id(id));else if(id!=null)throw bad("新建不能指定调整单编号");
            c.setRequestKey(requestKey);c.setSourceDocumentId(id(sourceDocumentId));c.setSourceItemId(id(sourceItemId));c.setWarehouseId(id(warehouseId));
            if(targetUnitPrice==null || !targetUnitPrice.matches("(?:0|[1-9][0-9]{0,15})(?:\\.[0-9]{1,8})?"))throw bad("正式单价格式无效，最多8位小数");
            BigDecimal price=new BigDecimal(targetUnitPrice);if(price.signum()<=0)throw bad("正式单价必须大于0");
            if(taxRate!=null){
                if(!taxRate.matches("(?:0|[1-9][0-9]{0,2})(?:\\.[0-9]{1,8})?"))throw bad("税率格式无效，最多8位小数");
                c.setTaxRate(new BigDecimal(taxRate));
            }
            c.setTargetUnitPrice(price);c.setReason(reason);return c;
        }
    }
    @Data public static class Submit extends Strict {
        @JsonDeserialize(using=TextOnly.class)
        private String adjustmentId;
        private Map<String,List<String>> startUserSelectAssignees;
        public ProjectStockCostAdjustmentCommandDTO.Submit command(){ProjectStockCostAdjustmentCommandDTO.Submit c=new ProjectStockCostAdjustmentCommandDTO.Submit();c.setAdjustmentId(id(adjustmentId));c.setStartUserSelectAssignees(people(startUserSelectAssignees));return c;}
    }
    @Data public static class Action extends Strict {
        @JsonDeserialize(using=TextOnly.class)
        private String adjustmentId,taskId,reason,signPicUrl;
        private List<String> attachments;
        private Map<String,List<String>> nextAssignees;
        public ProjectStockCostAdjustmentCommandDTO.TaskAction command(){
            if(taskId==null || taskId.trim().isEmpty())throw bad("审批任务编号不能为空");
            ProjectStockCostAdjustmentCommandDTO.TaskAction c=new ProjectStockCostAdjustmentCommandDTO.TaskAction();
            c.setAdjustmentId(id(adjustmentId));c.setTaskId(taskId);c.setReason(reason);c.setSignPicUrl(signPicUrl);c.setAttachments(attachments);c.setNextAssignees(people(nextAssignees));return c;
        }
    }
    public static Long id(String value){
        if(value==null || !value.matches("[1-9][0-9]*"))throw bad("业务编号必须为正整数字符串");
        try{return Long.valueOf(value);}catch(NumberFormatException e){throw bad("业务编号超出有效范围");}
    }
    private static Map<String,List<Long>> people(Map<String,List<String>> source){
        if(source==null)return null;Map<String,List<Long>> result=new LinkedHashMap<>();
        source.forEach((key,values)->{if(key==null || key.trim().isEmpty() || values==null)throw bad("办理人选择无效");List<Long> ids=new ArrayList<>();for(String value:values)ids.add(id(value));result.put(key,ids);});return result;
    }
    private static ServiceException bad(String reason){return new ServiceException(400,"库存成本调整请求失败："+reason);}
    public static class TextOnly extends JsonDeserializer<String> {
        @Override public String deserialize(JsonParser parser,DeserializationContext context)throws IOException {
            if(parser.currentToken()!=JsonToken.VALUE_STRING)throw bad("业务编号、单价和文本字段必须使用字符串");return parser.getText();
        }
    }
}
