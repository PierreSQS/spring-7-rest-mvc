package guru.springframework.spring7restmvc.mappers;

import guru.springframework.spring7restmvc.entities.Beer;
import guru.springframework.spring7restmvc.model.BeerDTO;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;

/**
 * Created by jt, Spring Framework Guru.
 * Modified by Pierrot on 05-12-2026
 */
@Mapper
public interface BeerMapper {

    // the DTO carries no order lines or categories; they are never set from a request body
    @Mapping(target = "beerOrderLines", ignore = true)
    @Mapping(target = "categories", ignore = true)
    Beer beerDtoToBeer(BeerDTO dto);

    BeerDTO beerToBeerDto(Beer beer);

    /**
     * Copies the fields a PATCH request carries onto an existing beer: MapStruct generates one null
     * check per property ({@code IGNORE}), so a new field needs no change in the service.
     * <p>
     * Never taken from the request body: the id (the beer was loaded by the id in the URL), the
     * version and the two dates (Hibernate maintains them), and the order lines and categories (the
     * DTO has no such fields).
     */
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "version", ignore = true)
    @Mapping(target = "createdDate", ignore = true)
    @Mapping(target = "updateDate", ignore = true)
    @Mapping(target = "beerOrderLines", ignore = true)
    @Mapping(target = "categories", ignore = true)
    void patchBeerFromDto(BeerDTO dto, @MappingTarget Beer beer);

}
